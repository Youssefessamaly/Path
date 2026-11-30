/**
 * A small, dependency-free SVG line chart — matches this app's existing "no UI/charting
 * library" convention (see admin-web/README.md). Good enough for a daily count trend over a
 * bounded window (<= 365 points); not meant to generalize beyond that.
 */
export function TrendChart({
  points,
  seriesLabel,
  color = 'var(--pathora-teal-600)',
}: {
  points: { date: string; value: number }[]
  seriesLabel: string
  color?: string
}) {
  const width = 640
  const height = 160
  const padding = 24

  if (points.length === 0) {
    return <p className="text-secondary">No data for this range.</p>
  }

  const maxValue = Math.max(...points.map((p) => p.value), 1)
  const stepX = points.length > 1 ? (width - padding * 2) / (points.length - 1) : 0

  const coordinates = points.map((point, index) => {
    const x = padding + index * stepX
    const y = height - padding - (point.value / maxValue) * (height - padding * 2)
    return { x, y, point }
  })

  const linePath = coordinates.map((c, i) => `${i === 0 ? 'M' : 'L'} ${c.x} ${c.y}`).join(' ')
  const areaPath = `${linePath} L ${coordinates[coordinates.length - 1].x} ${height - padding} L ${coordinates[0].x} ${height - padding} Z`

  return (
    <svg
      viewBox={`0 0 ${width} ${height}`}
      width="100%"
      height={height}
      role="img"
      aria-label={`${seriesLabel} over time`}
      preserveAspectRatio="none"
    >
      <line
        x1={padding}
        y1={height - padding}
        x2={width - padding}
        y2={height - padding}
        stroke="var(--pathora-border)"
      />
      <path d={areaPath} fill={color} opacity={0.08} stroke="none" />
      <path d={linePath} fill="none" stroke={color} strokeWidth={2} />
      {coordinates.length <= 60 &&
        coordinates.map((c, i) => <circle key={i} cx={c.x} cy={c.y} r={2} fill={color} />)}
      <text x={padding} y={height - 4} fontSize={11} fill="var(--pathora-text-tertiary)">
        {points[0].date}
      </text>
      <text x={width - padding} y={height - 4} fontSize={11} fill="var(--pathora-text-tertiary)" textAnchor="end">
        {points[points.length - 1].date}
      </text>
    </svg>
  )
}
