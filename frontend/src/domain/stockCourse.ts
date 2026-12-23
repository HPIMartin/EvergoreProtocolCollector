export type CourseStorage = 'stadtlager' | 'gildenlager'

export interface CourseReading {
  readonly readAt: Date
  readonly stadtlager: number
  readonly gildenlager: number
}

export interface StockCourse {
  readonly recentFrom: Date
  readonly readings: readonly CourseReading[]
}

export type CoursePeriod = 'recent' | 'all'

export function readingsOfPeriod(
  course: StockCourse,
  period: CoursePeriod,
): readonly CourseReading[] {
  return period === 'all'
    ? course.readings
    : course.readings.filter((reading) => reading.readAt >= course.recentFrom)
}
