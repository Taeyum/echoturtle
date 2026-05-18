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
  action: RobotCommandAction
  robot_name?: string
  data?: Record<string, unknown>
  reason?: string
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
}
