import { apiClient } from './client'

export type RobotCommandAction =
  | 'START_PATROL'
  | 'STOP'
  | 'EMERGENCY_STOP'
  | 'RESUME'
  | 'RETURN_TO_POINT'
  | 'END_PLOGGING'
  | 'SET_MODE_MANUAL'
  | 'SET_MODE_AUTO'
  | 'CLEAN_TRASH'
  | 'SPEAK'
  | 'EXPRESS'

export interface RobotCommandRequest {
  command: RobotCommandAction
  params?: Record<string, unknown>
}

export interface ManualControlRequest {
  linear_x: number
  angular_z: number
}

export interface RobotCommandResponse {
  command_id: string
  message_id: string
  dispatched_at: string
}

export const iotApi = {
  issueCommand: (robotId: string, body: RobotCommandRequest) =>
    apiClient.post<RobotCommandResponse>(`/iot/robots/${robotId}/commands`, body),

  issueManualControl: (robotId: string, body: ManualControlRequest) =>
    apiClient.post<RobotCommandResponse>(`/iot/robots/${robotId}/manual-control`, body),

  // robot 의 currentRaidId 를 갱신. 이후 잿슨이 publish 한 trash_detected 사진이
  // robot-collection consumer 의 raid_id lookup 으로 자동 해당 raid 에 grouping 된다.
  // 슈퍼어드민 RobotControlPage 에서 시연 raid 활성화 직후 한 번 호출하는 흐름.
  assignRobotToRaid: (robotId: string, raidId: string) =>
    apiClient.post<void>(`/admin/robots/${robotId}/assign-raid/${raidId}`),
}
