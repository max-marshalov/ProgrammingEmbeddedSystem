/*
 * 21_imu_stream.c — поток отсчётов LSM9DS1, 5 Гц в течение 10 с.
 *
 * Нужен, чтобы увидеть реакцию на наклон/поворот платы и убедиться,
 * что данные не стоят на месте. Магнитометр печатается реже, чем
 * акселерометр с гироскопом.
 */

#include "board.h"
#include "clock.h"
#include "i2c1.h"
#include "imu.h"
#include "stdlib.h"
#include "trace.h"

#define STREAM_MS 10000u
#define SAMPLE_MS 200u

static void print_i32(int32_t v)
{
    if (v < 0) {
        print("-");
        v = -v;
    }
    print_u32((uint32_t)v);
}

static void print_vec(const int16_t v[3])
{
    print("(");
    print_i32((int32_t)v[0]);
    print(",");
    print_i32((int32_t)v[1]);
    print(",");
    print_i32((int32_t)v[2]);
    print(")");
}

void probe_main(void)
{
    int16_t accel[3];
    int16_t gyro[3];
    int16_t mag[3];
    uint32_t elapsed = 0u;
    uint32_t sample = 0u;
    int rc;

    print("PROBE imu_stream\n");
    rc = i2c1_init(clock_apb1_hz(), 100000u);
    if (rc != I2C1_OK) {
        print("I2C init=");
        print_u32((uint32_t)rc);
        print("\n");
        return;
    }
    rc = imu_init();
    print("IMU init=");
    print_u32((uint32_t)rc);
    print("\n");
    if (rc != I2C1_OK) {
        return;
    }

    print("IMU stream: tilt/rotate the board\n");
    while (elapsed < STREAM_MS) {
        if (imu_read_accel(accel) == I2C1_OK &&
            imu_read_gyro(gyro) == I2C1_OK) {
            print("IMU t=");
            print_u32(elapsed);
            print(" accel=");
            print_vec(accel);
            print(" gyro=");
            print_vec(gyro);
            if ((sample % 5u) == 0u &&
                imu_read_mag(mag) == I2C1_OK) {
                print(" mag=");
                print_vec(mag);
            }
            print("\n");
        } else {
            print("IMU read_err\n");
            break;
        }
        sample++;
        delay_ms(SAMPLE_MS);
        elapsed += SAMPLE_MS;
    }

    print("IMU stream done samples=");
    print_u32(sample);
    print("\n");
    trace_event(TRACE_I2C, sample, (uint32_t)accel[0]);
}
