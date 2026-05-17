import os
from glob import glob
from setuptools import find_packages, setup

package_name = 'trashbot_perception'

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
        (os.path.join('share', package_name, 'rviz'),
            glob('rviz/*.rviz')),
    ],
    install_requires=['setuptools'],
    zip_safe=True,
    maintainer='박주형',
    maintainer_email='owo__omo@naver.com',
    description='Trashbot perception nodes (YOLO 3D detection, TF2 transform, aggregation).',
    license='Apache-2.0',
    extras_require={
        'test': [
            'pytest',
        ],
    },
    entry_points={
        'console_scripts': [
            'realsense_3d_publisher = trashbot_perception.realsense_3d_publisher:main',
            'detection_transformer = trashbot_perception.detection_transformer:main',
            'detection_visualizer = trashbot_perception.detection_visualizer:main',
            'trash_aggregator = trashbot_perception.trash_aggregator:main',
            'mock_detection_publisher = trashbot_perception.mock_detection_publisher:main',
            'realsense_stream_splitter = trashbot_perception.realsense_stream_splitter:main',
        ],
    },
)
