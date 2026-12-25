interface QueryProgressBarProps {
  active: boolean
  className?: string
}

export function QueryProgressBar({ active, className = '' }: QueryProgressBarProps) {
  if (!active) return null
  return (
    <div
      role="progressbar"
      aria-label="Updating query results"
      className={`relative h-0.5 w-full overflow-hidden rounded-full bg-primary/15 ${className}`}
    >
      <div className="h-full w-1/3 animate-pulse rounded-full bg-primary transition-all duration-300" />
    </div>
  )
}
