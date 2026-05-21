FROM arm64v8/ros:humble-ros-base-jammy

ARG DEBIAN_FRONTEND=noninteractive
ARG INSTALL_REALSENSE_ROS=1

SHELL ["/bin/bash", "-c"]

RUN apt-get update && apt-get install -y --no-install-recommends \
    bash-completion \
    build-essential \
    curl \
    git \
    iputils-ping \
    less \
    nano \
    python3-colcon-common-extensions \
    python3-pip \
    python3-rosdep \
    python3-vcstool \
    ros-humble-image-tools \
    ros-humble-rqt \
    ros-humble-rqt-image-view \
    ros-humble-rviz2 \
    tmux \
    usbutils \
    vim \
    v4l-utils \
    && rm -rf /var/lib/apt/lists/*

RUN if [[ "${INSTALL_REALSENSE_ROS}" == "1" ]]; then \
      apt-get update && apt-get install -y --no-install-recommends ros-humble-realsense2-camera && rm -rf /var/lib/apt/lists/*; \
    fi

RUN rosdep init 2>/dev/null || true

WORKDIR /workspace

COPY ros_entrypoint.sh /ros_entrypoint.sh
RUN chmod +x /ros_entrypoint.sh

ENTRYPOINT ["/ros_entrypoint.sh"]
CMD ["bash"]
