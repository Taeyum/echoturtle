cmake_minimum_required(VERSION 3.8)
project(trashbot_navigation)

find_package(ament_cmake REQUIRED)

install(DIRECTORY config launch maps rviz scripts
  DESTINATION share/${PROJECT_NAME}
)

install(PROGRAMS
  scripts/confirmed_trash_to_nav_goal.py
  scripts/trash_push_path_visualizer.py
  scripts/start_duri_real_motor_bridge.sh
  DESTINATION lib/${PROJECT_NAME}
)

ament_package()
