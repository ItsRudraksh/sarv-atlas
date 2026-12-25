import * as React from 'react'
import { toast } from 'sonner'
import {
  AlertCircle,
  CheckCircle2,
  FileSpreadsheet,
  Loader2,
  RefreshCw,
  Trash2,
  Upload,
  Users,
  X,
} from 'lucide-react'
import { useAtlasStore } from '@/store'
import { atlasApi } from '@/lib/atlasApi'
import { useFormatters } from '@/hooks/useFormatters'
import { cn } from '@/lib/format'
import type { UploadLimits } from '@/types/atlas'
import {
  Sheet,
  SheetContent,
  SheetDescription,
  SheetFooter,
  SheetHeader,
  SheetTitle,
} from '@/components/ui/sheet'
import { Button } from '@/components/ui/button'
import { Badge } from '@/components/ui/badge'
import { Progress } from '@/components/ui/progress'
import { ScrollArea } from '@/components/ui/scroll-area'

const DEFAULT_LIMITS: UploadLimits = {
  maxFileSizeBytes: 250 * 1024 * 1024,
  maxFileSizeMb: 250,
  allowedExtensions: ['.xlsx', '.xlsm', '.csv'],
  maxBatchFiles: 10,
  maxTotalWorkbooks: 50,
  currentWorkbooks: 0,
}

type QueueStatus = 'ready' | 'invalid' | 'uploading' | 'done' | 'error' | 'cancelled'

interface QueuedFile {
  id: string
  file: File
  status: QueueStatus
  validationError?: string
  error?: string
  pct: number
  stage: string
  rowCount?: number
}

function formatFileSize(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`
}

export function validateUploadFile(
  file: File,
  limits: UploadLimits,
  queueIndex: number,
): string | undefined {
  if (file.size <= 0) return 'File is empty (0 bytes).'
  if (file.size > limits.maxFileSizeBytes) {
    return `Exceeds ${limits.maxFileSizeMb} MB limit (${formatFileSize(file.size)}).`
  }
  const lower = file.name.toLowerCase()
  const extOk = limits.allowedExtensions.some((ext) => lower.endsWith(ext.toLowerCase()))
  if (!extOk) {
    return `Unsupported file type. Allowed: ${limits.allowedExtensions.join(', ')}`
  }
  if (queueIndex >= limits.maxBatchFiles) {
    return `Exceeds batch limit of ${limits.maxBatchFiles} files per upload.`
  }
  if (limits.currentWorkbooks + queueIndex + 1 > limits.maxTotalWorkbooks) {
    return `Library limit (${limits.maxTotalWorkbooks} workbooks) reached.`
  }
  return undefined
}

export function UploadDrawer({
  open,
  onOpenChange,
}: {
  open: boolean
  onOpenChange: (open: boolean) => void
}) {
  const refreshServerWorkbooks = useAtlasStore((s) => s.refreshWorkbooks)
  const fmt = useFormatters()

  const fileInputRef = React.useRef<HTMLInputElement | null>(null)
  const abortRef = React.useRef<AbortController | null>(null)
  const [dragging, setDragging] = React.useState(false)
  const [limits, setLimits] = React.useState<UploadLimits>(DEFAULT_LIMITS)
  const [queue, setQueue] = React.useState<QueuedFile[]>([])
  const [running, setRunning] = React.useState(false)

  React.useEffect(() => {
    if (!open) return
    const ctrl = new AbortController()
    atlasApi
      .getWorkbookLimits(ctrl.signal)
      .then((res) => {
        if (!ctrl.signal.aborted && res) setLimits(res)
      })
      .catch(() => {
        // Fallback to default limits if endpoint unavailable
      })
    return () => ctrl.abort()
  }, [open])

  const resetAll = () => {
    if (running) return
    setQueue([])
    if (fileInputRef.current) fileInputRef.current.value = ''
  }

  const enqueueFiles = (incoming: FileList | File[]) => {
    const arr = Array.from(incoming)
    if (arr.length === 0) return
    setQueue((prev) => {
      const existingNames = new Set(prev.map((q) => `${q.file.name}:${q.file.size}`))
      const next = [...prev]
      let validCount = next.filter((q) => q.status === 'ready' || q.status === 'done').length
      for (const f of arr) {
        const key = `${f.name}:${f.size}`
        if (existingNames.has(key)) continue
        existingNames.add(key)
        const err = validateUploadFile(f, limits, validCount)
        if (!err) validCount++
        next.push({
          id: `${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
          file: f,
          status: err ? 'invalid' : 'ready',
          validationError: err,
          pct: 0,
          stage: err ? 'Blocked' : 'Queued',
        })
      }
      return next
    })
  }

  const removeItem = (id: string) => {
    setQueue((prev) => prev.filter((item) => item.id !== id))
  }

  const cancelCurrent = () => {
    abortRef.current?.abort()
  }

  const runQueue = async (onlyFailed = false) => {
    if (running) return
    const targets = queue.filter((q) =>
      onlyFailed ? q.status === 'error' || q.status === 'cancelled' : q.status === 'ready',
    )
    if (targets.length === 0) return

    setRunning(true)
    let succeeded = 0
    let failed = 0

    for (const item of targets) {
      const ctrl = new AbortController()
      abortRef.current = ctrl

      setQueue((prev) =>
        prev.map((q) =>
          q.id === item.id
            ? { ...q, status: 'uploading', pct: 5, stage: 'Uploading…', error: undefined }
            : q,
        ),
      )

      try {
        const wb = await atlasApi.uploadWorkbook(
          item.file,
          (ev) => {
            setQueue((prev) =>
              prev.map((q) =>
                q.id === item.id
                  ? { ...q, pct: Math.min(99, Math.max(5, ev.percent)), stage: ev.stage || 'Indexing…' }
                  : q,
              ),
            )
          },
          ctrl.signal,
        )
        succeeded++
        setQueue((prev) =>
          prev.map((q) =>
            q.id === item.id
              ? { ...q, status: 'done', pct: 100, stage: 'Complete', rowCount: wb.rowCount }
              : q,
          ),
        )
      } catch (err) {
        const isAbort = err instanceof DOMException && err.name === 'AbortError'
        failed++
        setQueue((prev) =>
          prev.map((q) =>
            q.id === item.id
              ? {
                  ...q,
                  status: isAbort ? 'cancelled' : 'error',
                  stage: isAbort ? 'Cancelled' : 'Failed',
                  error: isAbort
                    ? 'Cancelled by user'
                    : err instanceof Error
                      ? err.message
                      : 'Upload failed',
                }
              : q,
          ),
        )
      } finally {
        abortRef.current = null
      }
    }

    setRunning(false)
    if (succeeded > 0) {
      await refreshServerWorkbooks()
      try {
        const updatedLimits = await atlasApi.getWorkbookLimits()
        setLimits(updatedLimits)
      } catch {
        // non-fatal
      }
      toast.success(
        succeeded === 1
          ? '1 workbook uploaded and shared with all team members.'
          : `${succeeded} workbooks uploaded and shared with all team members.`,
      )
    }
    if (failed > 0 && succeeded === 0) {
      toast.error(`${failed} upload${failed === 1 ? '' : 's'} failed. Review errors below.`)
    }
  }

  const readyCount = queue.filter((q) => q.status === 'ready').length
  const failedCount = queue.filter((q) => q.status === 'error' || q.status === 'cancelled').length
  const doneCount = queue.filter((q) => q.status === 'done').length
  const remainingSlots = Math.max(0, limits.maxTotalWorkbooks - limits.currentWorkbooks)

  return (
    <Sheet
      open={open}
      onOpenChange={(next) => {
        if (!next && !running) resetAll()
        onOpenChange(next)
      }}
    >
      <SheetContent side="right" className="flex w-full flex-col gap-0 p-0 sm:max-w-xl">
        <SheetHeader className="border-b border-border px-4 py-3.5 pr-12">
          <SheetTitle className="text-sm font-semibold">Upload Shared Workbooks</SheetTitle>
          <SheetDescription className="text-xs">
            Queue up to {limits.maxBatchFiles} files ({limits.allowedExtensions.join(', ')} · max{' '}
            {limits.maxFileSizeMb} MB each) to stream into the Atlas DuckDB engine.
          </SheetDescription>
        </SheetHeader>

        <ScrollArea className="min-h-0 flex-1">
          <div className="space-y-4 p-4">
            {/* Capacity & Team Sharing Banner */}
            <div className="rounded-xl border border-brand/25 bg-brand-soft/30 px-3.5 py-2.5 text-xs text-ink-secondary space-y-2">
              <div className="flex items-start gap-2.5">
                <Users className="mt-0.5 h-4 w-4 shrink-0 text-brand-text" />
                <p className="leading-relaxed">
                  <span className="font-semibold text-ink">Shared &amp; auto-cleaned.</span>{' '}
                  Workbooks are validated, deduplicated, and indexed into sorted ZSTD Parquet for
                  all authorized Sarv Biolabs users.
                </p>
              </div>
              <div className="flex flex-wrap items-center gap-2 pt-1 text-[11px] text-ink-muted">
                <Badge variant="outline" className="font-mono text-[10px]">
                  Library: {limits.currentWorkbooks} / {limits.maxTotalWorkbooks} ({remainingSlots} slots left)
                </Badge>
                <Badge variant="outline" className="font-mono text-[10px]">
                  Max {limits.maxFileSizeMb} MB/file
                </Badge>
                <Badge variant="outline" className="font-mono text-[10px]">
                  {limits.allowedExtensions.join(' · ')}
                </Badge>
              </div>
            </div>

            {/* Multi-file Dropzone */}
            <div
              onDragOver={(e) => {
                e.preventDefault()
                if (!running) setDragging(true)
              }}
              onDragLeave={() => setDragging(false)}
              onDrop={(e) => {
                e.preventDefault()
                setDragging(false)
                if (running) return
                if (e.dataTransfer.files?.length) enqueueFiles(e.dataTransfer.files)
              }}
              onClick={() => {
                if (!running) fileInputRef.current?.click()
              }}
              role="button"
              tabIndex={0}
              onKeyDown={(e) => {
                if ((e.key === 'Enter' || e.key === ' ') && !running) {
                  e.preventDefault()
                  fileInputRef.current?.click()
                }
              }}
              className={cn(
                'flex cursor-pointer flex-col items-center justify-center rounded-xl border-2 border-dashed px-5 py-7 text-center atlas-transition',
                running && 'pointer-events-none opacity-60',
                dragging
                  ? 'border-brand bg-brand-soft/40'
                  : 'border-border bg-surface-subtle/40 hover:border-border-strong hover:bg-surface-subtle/70',
              )}
            >
              <input
                ref={fileInputRef}
                type="file"
                multiple
                accept={limits.allowedExtensions.join(',')}
                className="hidden"
                onChange={(e) => {
                  if (e.target.files?.length) enqueueFiles(e.target.files)
                  e.target.value = ''
                }}
              />
              <div className="flex h-10 w-10 items-center justify-center rounded-lg border border-border bg-surface text-brand-text">
                <Upload className="h-5 w-5" />
              </div>
              <p className="mt-3 text-sm font-medium text-ink">
                Drop one or more workbooks here, or click to browse
              </p>
              <p className="mt-1 text-xs text-ink-muted">
                Files are checked against server limits instantly and uploaded sequentially 1-by-1.
              </p>
            </div>

            {/* Upload Queue List */}
            {queue.length > 0 && (
              <div className="space-y-2">
                <div className="flex items-center justify-between text-xs">
                  <span className="font-semibold text-ink">
                    Upload Queue ({queue.length} {queue.length === 1 ? 'file' : 'files'})
                  </span>
                  <span className="text-[11px] text-ink-muted">
                    {doneCount > 0 && `${doneCount} done`}
                    {doneCount > 0 && readyCount > 0 && ' · '}
                    {readyCount > 0 && `${readyCount} ready`}
                    {failedCount > 0 && ` · ${failedCount} failed`}
                  </span>
                </div>

                {queue.map((item) => (
                  <div
                    key={item.id}
                    className={cn(
                      'rounded-xl border p-3 space-y-2',
                      item.status === 'invalid' || item.status === 'error'
                        ? 'border-danger/35 bg-danger-soft/20'
                        : item.status === 'done'
                          ? 'border-emerald-500/30 bg-emerald-500/5'
                          : 'border-border bg-surface',
                    )}
                  >
                    <div className="flex items-center justify-between gap-2.5">
                      <div className="flex min-w-0 items-center gap-2.5">
                        <div className="flex h-8 w-8 shrink-0 items-center justify-center rounded-lg bg-brand-soft text-brand-text">
                          {item.status === 'uploading' ? (
                            <Loader2 className="h-4 w-4 animate-spin" />
                          ) : item.status === 'done' ? (
                            <CheckCircle2 className="h-4 w-4 text-emerald-500" />
                          ) : item.status === 'invalid' || item.status === 'error' ? (
                            <AlertCircle className="h-4 w-4 text-danger" />
                          ) : (
                            <FileSpreadsheet className="h-4 w-4" />
                          )}
                        </div>
                        <div className="min-w-0">
                          <div className="truncate text-xs font-semibold text-ink">
                            {item.file.name}
                          </div>
                          <div className="text-[11px] text-ink-muted tabular-nums">
                            {formatFileSize(item.file.size)}
                            {item.rowCount !== undefined &&
                              ` · ${fmt.formatInt(item.rowCount)} rows indexed`}
                            {item.status === 'uploading' && ` · ${item.stage} (${Math.round(item.pct)}%)`}
                          </div>
                        </div>
                      </div>

                      <div className="flex shrink-0 items-center gap-1.5">
                        {item.status === 'ready' && (
                          <Badge variant="secondary" className="text-[10px]">
                            Ready
                          </Badge>
                        )}
                        {item.status === 'done' && (
                          <Badge className="bg-emerald-500/15 text-emerald-600 dark:text-emerald-400 text-[10px]">
                            Shared
                          </Badge>
                        )}
                        {item.status === 'invalid' && (
                          <Badge variant="destructive" className="text-[10px]">
                            Blocked
                          </Badge>
                        )}
                        {item.status === 'error' && (
                          <Badge variant="destructive" className="text-[10px]">
                            Failed
                          </Badge>
                        )}
                        {item.status === 'cancelled' && (
                          <Badge variant="outline" className="text-[10px]">
                            Cancelled
                          </Badge>
                        )}
                        {item.status === 'uploading' ? (
                          <Button
                            variant="ghost"
                            size="icon-xs"
                            title="Cancel this upload"
                            onClick={cancelCurrent}
                          >
                            <X className="h-3.5 w-3.5" />
                          </Button>
                        ) : (
                          !running && (
                            <Button
                              variant="ghost"
                              size="icon-xs"
                              title="Remove from queue"
                              onClick={() => removeItem(item.id)}
                            >
                              <Trash2 className="h-3.5 w-3.5 text-ink-muted" />
                            </Button>
                          )
                        )}
                      </div>
                    </div>

                    {item.status === 'uploading' && (
                      <Progress value={Math.min(100, Math.max(5, item.pct))} />
                    )}

                    {(item.validationError || item.error) && (
                      <p className="text-[11px] text-danger">
                        {item.validationError || item.error}
                      </p>
                    )}
                  </div>
                ))}
              </div>
            )}
          </div>
        </ScrollArea>

        <SheetFooter className="border-t border-border bg-muted/30 px-4 py-3">
          <div className="flex w-full items-center justify-between gap-2">
            <Button
              variant="ghost"
              size="sm"
              onClick={resetAll}
              disabled={queue.length === 0 || running}
            >
              Clear Queue
            </Button>
            <div className="flex items-center gap-2">
              {failedCount > 0 && !running && (
                <Button
                  variant="outline"
                  size="sm"
                  onClick={() => void runQueue(true)}
                  className="gap-1.5"
                >
                  <RefreshCw className="h-3.5 w-3.5" />
                  Retry Failed ({failedCount})
                </Button>
              )}
              <Button
                variant="default"
                size="sm"
                disabled={readyCount === 0 || running}
                onClick={() => void runQueue(false)}
                className="gap-1.5"
              >
                {running ? (
                  <>
                    <Loader2 className="h-3.5 w-3.5 animate-spin" />
                    Uploading Queue…
                  </>
                ) : (
                  <>
                    <CheckCircle2 className="h-3.5 w-3.5" />
                    Upload {readyCount > 0 ? `${readyCount} ` : ''}File{readyCount === 1 ? '' : 's'}
                  </>
                )}
              </Button>
            </div>
          </div>
        </SheetFooter>
      </SheetContent>
    </Sheet>
  )
}
