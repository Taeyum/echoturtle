import os
from glob import glob
from setuptools import find_packages, setup

package_name = 'trashbot_mqtt_bridge'

setup(
    name=package_name,
    version='0.0.0',
    packages=find_packages(exclude=['test']),
    data_files=[
        ('share/ament_index/resource_index/packages',
            ['resource/' + package_name]),
        ('share/' + package_name, ['package.xml']),
        (os.path.join('share', package_name, 'launch'),
            glob('launch/*.launch.py')),
    ],
    install_requires=['setuptools', 'paho-mqtt'],
    zip_safe=True,
    maintainer='박주형',
    maintainer_email='owo__omo@naver.com',
    description='MQTT bridge nodes for the Eco Turtle backend API contract.',
    license='Apache-2.0',
    extras_require={
        'test': [
            'pytest',
        ],
    },
    entry_points={
        'console_scripts': [
            'trash_event_bridge = trashbot_mqtt_bridge.trash_event_bridge:main',
            'trash_snapshot_event_bridge = trashbot_mqtt_bridge.trash_snapshot_event_bridge:main',
            'media_uploader_test = trashbot_mqtt_bridge.media_uploader_test:main',
            'robot_status_publisher = trashbot_mqtt_bridge.robot_status_publisher:main',
            'server_command_bridge = trashbot_mqtt_bridge.server_command_bridge:main',
        ],
    },
)
