export const ROUTES = {
  HOME:              '/',
  ONBOARDING:        '/onboard',
  RECORD_LIST:       '/record',
  RECORD_DETAIL:     '/record/:id',
  USER_RECORD:       '/record/user/:id',
  RAID:              '/raid',
  RAID_EXPLORE:      '/raid/explore',
  RAID_DETAIL:       '/raid/:id',
  RAID_CONTROL:      '/raid/:id/control',
  RAID_CREATE:       '/raid/create',
  RAID_EDIT:         '/raid/:id/edit',
  TURTLE:            '/turtle',
  SHARE:             '/share/:participationId',
  LOGIN:             '/login',
  SIGNUP:            '/signup',
  SIGNUP_NICKNAME:   '/signup/nickname',
  MY_INFO:           '/myinfo',
  NOTIFICATIONS:     '/notifications',
} as const

export const buildRoute = {
  recordDetail:    (id: string) => `/record/${id}`,
  userRecord:      (id: string) => `/record/user/${id}`,
  raidDetail:      (id: string) => `/raid/${id}`,
  raidControl:     (id: string) => `/raid/${id}/control`,
  raidEdit:        (id: string) => `/raid/${id}/edit`,
  share:           (participationId: string) => `/share/${participationId}`,
}
