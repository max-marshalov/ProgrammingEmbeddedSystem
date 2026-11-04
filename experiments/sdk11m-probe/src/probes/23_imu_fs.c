/*
 * 23_imu_fs.c — проверка подозрительного канала акселерометра LSM9DS1.
 *
 * Штатный режим: ±2 g, 119 Hz. Здесь временно включаем ±16 g и читаем
 * те же байты, чтобы понять, насыщается ли АЦП или проблема в датчике.
 * Значения печатаются в little- и big-endian, а также в mg для ±16 g.
 */

#include "board.h"
#include "clock.h"
#include "i2c1.h"
#include "imu.h"
#include "stdlib.h"
#include "uart6.h"

#define ACCEL_FS_16G_10HZ 0x38u

static void print_byte(uint8_t v)
{
    static const char hex[] = "0123456789abcdef";
    uart_putc(hex[(v >> 4) & 0x0Fu]);
    uart_putc(hex[v & 0x0Fu]);
}

static int write8(uint8_t addr, uint8_t reg, uint8_t value)
{
    uint8_t buf[2];
    buf[0] = reg;
    buf[1] = value;
    return i2c1_write(addr, buf, sizeof(buf));
}

static int read8(uint8_t addr, uint8_t reg, uint8_t *value)
{
    return i2c1_write_read(addr, &reg, 1u, value, 1u);
}

static void print_raw_le_be(const uint8_t b[6])
{
    for (uint32_t i = 0u; i < 3u; i++) {
        int16_t le = (int16_t)((uint16_t)b[i * 2u] |
                               ((uint16_t)b[i * 2u + 1u] << 8));
        int16_t be = (int16_t)(((uint16_t)b[i * 2u] << 8) |
                               (uint16_t)b[i * 2u + 1u]);
        print(" axis");
        print_u32(i);
        print(" le=");
        print_u32((uint32_t)le);
        print(" be=");
        print_u32((uint32_t)be);
    }
    print("\n");
}

void probe_main(void)
{
    uint8_t b[6] __attribute__((aligned(2)));
    uint8_t reg = 0x28u;
    uint8_t ctrl = 0u;
    uint8_t status = 0u;
    int rc;

    print("PROBE imu_fs\n");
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

    rc = read8(IMU_AG_ADDR, 0x20u, &ctrl);
    print("CTRL_REG6_XL before=0x");
    print_byte(ctrl);
    print(" rc=");
    print_u32((uint32_t)rc);
    print("\n");

    rc = write8(IMU_AG_ADDR, 0x20u, ACCEL_FS_16G_10HZ);
    print("set +-16g/10Hz rc=");
    print_u32((uint32_t)rc);
    print("\n");
    delay_ms(100u);
    rc = read8(IMU_AG_ADDR, 0x20u, &ctrl);
    print("CTRL_REG6_XL after=0x");
    print_byte(ctrl);
    print(" rc=");
    print_u32((uint32_t)rc);
    print("\n");

    rc = read8(IMU_AG_ADDR, 0x27u, &status);
    print("STATUS_XL=0x");
    print_byte(status);
    print(" rc=");
    print_u32((uint32_t)rc);
    print("\n");

    rc = i2c1_write_read(IMU_AG_ADDR, &reg, 1u, b, sizeof(b));
    print("burst rc=");
    print_u32((uint32_t)rc);
    print(" bytes=");
    for (uint32_t i = 0u; i < sizeof(b); i++) {
        print_byte(b[i]);
        print(" ");
    }
    print("\n");
    print_raw_le_be(b);

    rc = write8(IMU_AG_ADDR, 0x20u, 0x60u);
    print("restore +-2g/119Hz rc=");
    print_u32((uint32_t)rc);
    print("\n");
}
