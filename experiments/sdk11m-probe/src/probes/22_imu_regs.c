/*
 * 22_imu_regs.c — диагностика регистров LSM9DS1.
 *
 * Проверяет, что записанные конфигурационные регистры читаются
 * обратно, и печатает сырые байты OUT_*_XL побайтно и одним burst.
 */

#include "board.h"
#include "clock.h"
#include "i2c1.h"
#include "imu.h"
#include "stdlib.h"
#include "uart6.h"

static void print_byte(uint8_t v)
{
    static const char hex[] = "0123456789abcdef";
    uart_putc(hex[(v >> 4) & 0x0Fu]);
    uart_putc(hex[v & 0x0Fu]);
}

static int read8(uint8_t addr, uint8_t reg, uint8_t *value)
{
    return i2c1_write_read(addr, &reg, 1u, value, 1u);
}

static void print_reg(uint8_t addr, uint8_t reg, const char *name)
{
    uint8_t value = 0u;
    int rc = read8(addr, reg, &value);
    print(name);
    print("=0x");
    print_byte(value);
    print(" rc=");
    print_u32((uint32_t)rc);
    print("\n");
}

void probe_main(void)
{
    uint8_t data[6] __attribute__((aligned(2)));
    uint8_t reg;
    int rc;

    print("PROBE imu_regs\n");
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
    delay_ms(100u);

    print_reg(IMU_AG_ADDR, 0x20u, "AG CTRL_REG6_XL");
    print_reg(IMU_AG_ADDR, 0x10u, "AG CTRL_REG1_G");
    print_reg(IMU_AG_ADDR, 0x22u, "AG CTRL_REG8");
    print_reg(IMU_AG_ADDR, 0x17u, "AG STATUS_G");
    print_reg(IMU_AG_ADDR, 0x27u, "AG STATUS_XL");
    print_reg(IMU_MAG_ADDR, 0x20u, "MAG CTRL_REG1_M");
    print_reg(IMU_MAG_ADDR, 0x22u, "MAG CTRL_REG3_M");
    print_reg(IMU_MAG_ADDR, 0x27u, "MAG STATUS_M");

    print("AG bytes one-by-one:\n");
    for (uint8_t r = 0x28u; r <= 0x2Du; r++) {
        uint8_t v = 0u;
        rc = read8(IMU_AG_ADDR, r, &v);
        print("  [0x");
        print_byte(r);
        print("]=0x");
        print_byte(v);
        print(" rc=");
        print_u32((uint32_t)rc);
        print("\n");
    }

    reg = 0x28u;
    rc = i2c1_write_read(IMU_AG_ADDR, &reg, 1u, data, sizeof(data));
    print("AG burst rc=");
    print_u32((uint32_t)rc);
    print(" bytes=");
    for (uint32_t i = 0u; i < sizeof(data); i++) {
        print_byte(data[i]);
        print(" ");
    }
    print("\n");
}
