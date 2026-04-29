export const featureFlags = {
  raidStartNotification: import.meta.env.VITE_FEATURE_RAID_START_NOTIFICATION === 'true',
  webPush: import.meta.env.VITE_FEATURE_WEB_PUSH === 'true' || import.meta.env.VITE_ENABLE_PUSH === 'true',
} as const
