#ifndef IMU_H
#define IMU_H

#include <stdint.h>

#define IMU_AG_ADDR 0x6Au
#define IMU_MAG_ADDR 0x1Cu

#define IMU_WHO_AM_I 0x0Fu

int imu_init(void);
int imu_who_am_i(uint8_t *ag, uint8_t *mag);
int imu_read_accel(int16_t v[3]);
int imu_read_gyro(int16_t v[3]);
int imu_read_mag(int16_t v[3]);

#endif
