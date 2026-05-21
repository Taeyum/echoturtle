export const SOCKET_URL = 'wss://api.echoturtle.kr/ws/turtles'

export const SOCKET_EVENTS = {
  TURTLE_MOVE:         'turtle_move',
  TRASH_COLLECTED:     'trash_collected',
  RAID_STATUS_CHANGE:  'raid_status_change',
  CHAT_MESSAGE:        'chat_message',
} as const
