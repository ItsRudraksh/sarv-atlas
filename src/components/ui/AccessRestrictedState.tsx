import { ShieldAlert, RotateCcw } from 'lucide-react'
import { Button } from '@/components/ui/button'

interface AccessRestrictedStateProps {
  message?: string | null
  onReset?: () => void
  className?: string
}

export function AccessRestrictedState({
  message,
  onReset,
  className = '',
}: AccessRestrictedStateProps) {
  return (
    <div
      className={`flex flex-col items-center justify-center rounded-xl border border-amber-500/30 bg-amber-500/5 px-6 py-12 text-center ${className}`}
    >
      <div className="mb-3 flex h-12 w-12 items-center justify-center rounded-full border border-amber-500/30 bg-amber-500/10 text-amber-500">
        <ShieldAlert className="h-6 w-6" />
      </div>
      <h3 className="text-base font-semibold text-foreground">
        Restricted — Company Data Protected
      </h3>
      <p className="mt-1.5 max-w-md text-sm text-muted-foreground">
        {message ||
          'Sarv Biolabs internal sales and shipment records are restricted. Contact your Administrator to request the View Own Company Data permission.'}
      </p>
      {onReset && (
        <Button
          variant="outline"
          size="sm"
          onClick={onReset}
          className="mt-4 gap-1.5"
        >
          <RotateCcw className="h-3.5 w-3.5" />
          Clear Search &amp; Filters
        </Button>
      )}
    </div>
  )
}
