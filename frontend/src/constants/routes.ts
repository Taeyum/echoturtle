export const ROUTES = {
  HOME:              '/',
  ONBOARDING:        '/onboard',
  RECORD_LIST:       '/record',
  RAID:              '/raid',
  RAID_EXPLORE:      '/raid/explore',
  RAID_DETAIL:       '/raid/:id',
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
  raidDetail:      (id: string) => `/raid/${id}`,
  raidEdit:        (id: string) => `/raid/${id}/edit`,
  share:           (participationId: string) => `/share/${participationId}`,
}
