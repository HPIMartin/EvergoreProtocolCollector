import type { Role } from './account.ts'

export const UNKNOWN_ROLE = 'unknown'

export type LoginRole = Role | typeof UNKNOWN_ROLE

export interface Me {
  readonly name: string
  readonly canChangePassword: boolean
  readonly notice: boolean
  readonly role: LoginRole
}
