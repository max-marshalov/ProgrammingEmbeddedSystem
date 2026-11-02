/*
 * 20_imu_id.c — идентификация и первый отсчёт LSM9DS1.
 *
 * Ожидаемые WHO_AM_I: 0x68 для акселерометра/гироскопа (0x6A)
 * и 0x3D для магнитометра (0x1C). Печатаются сырые отсчёты и
 * приблизительные физические величины в целых единицах.
 */

#include "board.h"
#include "clock.h"
#include "i2c1.h"
#include "imu.h"
#include "stdlib.h"
#include "trace.h"

static void print_i32(int32_t v)
{
    if (v < 0) {
        print("-");
        v = -v;
    }
    print_u32((uint32_t)v);
}

static void print_vec(const char *tag, const int16_t v[3])
{
    print(tag);
    print("=(");
    print_i32((int32_t)v[0]);
    print(",");
    print_i32((int32_t)v[1]);
    print(",");
    print_i32((int32_t)v[2]);
    print(")");
}

static int32_t accel_mg(int16_t raw)
{
    return (int32_t)raw * 61 / 1000;
}

static int32_t gyro_mdps(int16_t raw)
{
    return (int32_t)raw * 875 / 100;
}

static int32_t mag_mgauss(int16_t raw)
{
    return (int32_t)raw * 14 / 100;
}

static void print_scaled(const char *tag, const int16_t v[3],
                         int32_t (*scale)(int16_t))
{
    print(tag);
    print("=(");
    print_i32(scale(v[0]));
    print(",");
    print_i32(scale(v[1]));
    print(",");
    print_i32(scale(v[2]));
    print(")");
}

void probe_main(void)
{
    uint8_t ag = 0u;
    uint8_t mag = 0u;
    int16_t accel[3] = {0, 0, 0};
    int16_t gyro[3] = {0, 0, 0};
    int16_t magv[3] = {0, 0, 0};
    int rc;

    print("PROBE imu_id\n");
    rc = i2c1_init(clock_apb1_hz(), 100000u);
    print("I2C init=");
    print_u32((uint32_t)rc);
    print("\n");
    if (rc != I2C1_OK) {
        return;
    }

    rc = imu_who_am_i(&ag, &mag);
    print("IMU who_ag=0x");
    print_hex(ag);
    print(" who_mag=0x");
    print_hex(mag);
    print(" rc=");
    print_u32((uint32_t)rc);
    print("\n");

    rc = imu_init();
    print("IMU init=");
    print_u32((uint32_t)rc);
    print("\n");
    if (rc != I2C1_OK) {
        return;
    }

    delay_ms(100u);
    if (imu_read_accel(accel) == I2C1_OK) {
        print_vec("IMU accel_raw", accel);
        print("\n");
        print_scaled("IMU accel_mg", accel, accel_mg);
        print("\n");
    }
    if (imu_read_gyro(gyro) == I2C1_OK) {
        print_vec("IMU gyro_raw", gyro);
        print("\n");
        print_scaled("IMU gyro_mdps", gyro, gyro_mdps);
        print("\n");
    }
    if (imu_read_mag(magv) == I2C1_OK) {
        print_vec("IMU mag_raw", magv);
        print("\n");
        print_scaled("IMU mag_mgauss", magv, mag_mgauss);
        print("\n");
    }

    trace_event(TRACE_I2C, ((uint32_t)ag << 8) | mag,
                (uint32_t)accel[0]);
}
