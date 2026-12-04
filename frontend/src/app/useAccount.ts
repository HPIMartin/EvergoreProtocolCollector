import { useState } from 'react'

import type { SessionApi } from '../api'
import { Unauthorized } from '../api'
import type { LoginRole } from '../domain'
import type { PageFrameAccount } from '../ui'

import { hrefOf } from './href.ts'
import { passwordPath } from './route.ts'
import { useLoad } from './useLoad.ts'

const LOGIN_PAGE = '/login'

export interface AccountState {
  readonly account: PageFrameAccount | undefined
  readonly role: LoginRole | undefined
  readonly noticeStands: boolean
  readonly onNoticeUnderstood: () => void
}

export function useAccount(
  session: SessionApi,
  navigate: (target: string) => void,
  follow: (href: string) => void,
): AccountState {
  const load = useLoad(() => session.me(), 'me')
  const [logOutFailed, setLogOutFailed] = useState(false)
  const [noticeUnderstood, setNoticeUnderstood] = useState(false)
  const onNoticeUnderstood = () => {
    setNoticeUnderstood(true)
    session.understandNotice().catch(() => undefined)
  }
  const accountNotKnown: AccountState = {
    account: undefined,
    role: undefined,
    noticeStands: false,
    onNoticeUnderstood,
  }

  return load.accept<AccountState>({
    loading: () => accountNotKnown,
    loaded: (me) => ({
      role: me.role,
      account: {
        name: me.name,
        canChangePassword: me.canChangePassword,
        logOutFailed,
        onLogOut: () => {
          setLogOutFailed(false)
          session.logOut().then(
            () => {
              navigate(LOGIN_PAGE)
            },
            (failure: unknown) => {
              if (failure instanceof Unauthorized) {
                navigate(LOGIN_PAGE)
              } else {
                setLogOutFailed(true)
              }
            },
          )
        },
        onChangePassword: () => {
          follow(hrefOf(passwordPath()))
        },
      },
      noticeStands: me.notice && !noticeUnderstood,
      onNoticeUnderstood,
    }),
    unauthorized: () => accountNotKnown,
    forbidden: () => accountNotKnown,
    noSuchPage: () => accountNotKnown,
    failed: () => accountNotKnown,
  })
}
