import {
  Forbidden,
  MalformedResponse,
  RequestFailed,
  Unauthorized,
} from './apiErrors.ts'

const UNAUTHORIZED = 401
const FORBIDDEN = 403

export function refuseUnlessOk(response: Response): void {
  if (response.status === UNAUTHORIZED) {
    throw new Unauthorized()
  }
  if (response.status === FORBIDDEN) {
    throw new Forbidden()
  }
  if (!response.ok) {
    throw new RequestFailed(response.status)
  }
}

export async function jsonOf(response: Response): Promise<unknown> {
  try {
    return await response.json()
  } catch {
    throw new MalformedResponse('The API answered a body that is not JSON')
  }
}

export async function bodyOf(response: Response): Promise<unknown> {
  refuseUnlessOk(response)

  return jsonOf(response)
}
