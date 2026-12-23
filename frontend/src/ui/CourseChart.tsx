import type { CourseReading, CourseStorage } from '../domain'

import type { ChartMark } from './courseChartGeometry.ts'
import { courseChartGeometry } from './courseChartGeometry.ts'
import { formatCount, formatTimestamp } from './format.ts'

export interface CourseChartProps {
  readonly readings: readonly CourseReading[]
}

const NAME =
  'Verlauf des Bestands: je eine Linie für das Stadtlager und das Gildenlager'
const CIRCLE_RADIUS = 4
const SQUARE_SIDE = 6
const LEGEND_WIDTH = 24
const LEGEND_HEIGHT = 16

const percent = (value: number): string => `${String(value)}%`

function Mark({ storage }: { readonly storage: CourseStorage }) {
  return storage === 'stadtlager' ? (
    <circle
      className="course-chart__mark course-chart__mark--stadtlager"
      r={CIRCLE_RADIUS}
    />
  ) : (
    <rect
      className="course-chart__mark course-chart__mark--gildenlager"
      height={SQUARE_SIDE}
      width={SQUARE_SIDE}
      x={-SQUARE_SIDE / 2}
      y={-SQUARE_SIDE / 2}
    />
  )
}

function Line({
  storage,
  marks,
}: {
  readonly storage: CourseStorage
  readonly marks: readonly ChartMark[]
}) {
  return (
    <g data-testid={`course-chart-line-${storage}`}>
      {marks.flatMap((from, at) => {
        const to = marks[at + 1]

        return to === undefined
          ? []
          : [
              <line
                className={`course-chart__line course-chart__line--${storage}`}
                key={at}
                x1={percent(from.x)}
                x2={percent(to.x)}
                y1={percent(from.y)}
                y2={percent(to.y)}
              />,
            ]
      })}
    </g>
  )
}

function Points({
  storage,
  marks,
}: {
  readonly storage: CourseStorage
  readonly marks: readonly ChartMark[]
}) {
  return marks.map((mark, at) => (
    <svg
      className="course-chart__point"
      data-testid={`course-chart-point-${storage}`}
      key={at}
      x={percent(mark.x)}
      y={percent(mark.y)}
    >
      <Mark storage={storage} />
    </svg>
  ))
}

function LegendItem({
  storage,
  name,
}: {
  readonly storage: CourseStorage
  readonly name: string
}) {
  const middle = LEGEND_HEIGHT / 2

  return (
    <li className="course-chart__legend-item">
      <svg
        aria-hidden="true"
        className="course-chart__legend-mark"
        height={LEGEND_HEIGHT}
        width={LEGEND_WIDTH}
      >
        <line
          className={`course-chart__line course-chart__line--${storage}`}
          x1={0}
          x2={LEGEND_WIDTH}
          y1={middle}
          y2={middle}
        />
        <svg className="course-chart__point" x={LEGEND_WIDTH / 2} y={middle}>
          <Mark storage={storage} />
        </svg>
      </svg>
      {name}
    </li>
  )
}

export function CourseChart({ readings }: CourseChartProps) {
  const geometry = courseChartGeometry(readings)

  return (
    <div className="course-chart" data-testid="course-chart">
      <ul className="course-chart__legend" data-testid="course-chart-legend">
        <LegendItem name="Stadtlager" storage="stadtlager" />
        <LegendItem name="Gildenlager" storage="gildenlager" />
      </ul>
      <div className="course-chart__body">
        <div className="course-chart__scale">
          {geometry.highest > 0 && (
            <span
              className="course-chart__label"
              data-testid="course-chart-scale-top"
            >
              {formatCount(geometry.highest)}
            </span>
          )}
          <span
            className="course-chart__label course-chart__label--foot"
            data-testid="course-chart-scale-foot"
          >
            {formatCount(0)}
          </span>
        </div>
        <div className="course-chart__plot">
          <svg aria-label={NAME} className="course-chart__drawing" role="img">
            <line
              className="course-chart__foot"
              data-testid="course-chart-foot"
              x1="0%"
              x2="100%"
              y1="100%"
              y2="100%"
            />
            <Line marks={geometry.stadtlager} storage="stadtlager" />
            <Line marks={geometry.gildenlager} storage="gildenlager" />
            <Points marks={geometry.stadtlager} storage="stadtlager" />
            <Points marks={geometry.gildenlager} storage="gildenlager" />
          </svg>
        </div>
        <div className="course-chart__moments">
          <span
            className="course-chart__label"
            data-testid="course-chart-moment-first"
          >
            {formatTimestamp(geometry.first.toISOString())}
          </span>
          <span
            className="course-chart__label"
            data-testid="course-chart-moment-last"
          >
            {formatTimestamp(geometry.last.toISOString())}
          </span>
        </div>
      </div>
    </div>
  )
}
