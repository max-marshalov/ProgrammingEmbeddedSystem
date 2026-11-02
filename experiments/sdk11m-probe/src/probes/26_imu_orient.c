/*
 * 26_imu_orient.c — шесть ориентаций платы для проверки акселерометра.
 *
 * Пользователь последовательно держит плату: экраном вверх, экраном
 * вниз, на левом ребре, на правом ребре, на верхнем ребре, на нижнем.
 * Проба печатает фазу и несколько отсчётов; по смене знака/величины
 * можно отличить смещение датчика от ошибки осей.
 */

#include "board.h"
#include "clock.h"
#include "i2c1.h"
#include "imu.h"
#include "stdlib.h"
#include "trace.h"

#define PHASE_COUNT 6u
#define SAMPLES_PER_PHASE 8u
#define SAMPLE_MS 200u
#define SETTLE_MS 1000u
#define GAP_MS 300u

static const char *const phase_names[PHASE_COUNT] = {
    "screen_up",
    "screen_down",
    "left_edge_down",
    "right_edge_down",
    "top_edge_down",
    "bottom_edge_down"
};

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

void probe_main(void)
{
    int16_t accel[3];
    int16_t gyro[3];
    int16_t mag[3];
    int rc;

    print("PROBE imu_orient\n");
    rc = i2c1_init(clock_apb1_hz(), 100000u);
    print("I2C init=");
    print_u32((uint32_t)rc);
    print("\n");
    if (rc != I2C1_OK) {
        return;
    }

    rc = imu_init();
    print("IMU init=");
    print_u32((uint32_t)rc);
    print("\n");
    if (rc != I2C1_OK) {
        return;
    }

    print("ORIENT sequence: screen_up, screen_down, left_edge_down, "
          "right_edge_down, top_edge_down, bottom_edge_down\n");
    delay_ms(5000u);

    for (uint32_t phase = 0u; phase < PHASE_COUNT; phase++) {
        print("ORIENT phase=");
        print_u32(phase);
        print(" label=");
        print(phase_names[phase]);
        print(" start\n");
        delay_ms(SETTLE_MS);

        for (uint32_t i = 0u; i < SAMPLES_PER_PHASE; i++) {
            if (imu_read_accel(accel) != I2C1_OK ||
                imu_read_gyro(gyro) != I2C1_OK ||
                imu_read_mag(mag) != I2C1_OK) {
                print("ORIENT read_err phase=");
                print_u32(phase);
                print("\n");
                break;
            }
            print("ORIENT phase=");
            print_u32(phase);
            print(" sample=");
            print_u32(i);
            print(" ");
            print_vec("accel_raw", accel);
            print(" ");
            print_vec("gyro_raw", gyro);
            print(" ");
            print_vec("mag_raw", mag);
            print("\n");
            delay_ms(SAMPLE_MS);
        }
        delay_ms(GAP_MS);
    }

    print("ORIENT done\n");
    trace_event(TRACE_I2C, 0x0A26u, PHASE_COUNT);
}
