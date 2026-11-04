/*
 * imu.c — LSM9DS1: акселерометр/гироскоп (0x6A) и магнитометр (0x1C).
 *
 * Только polled I2C, без FIFO и прерываний. Регистры взяты из
 * datasheet: CTRL_REG6_XL/CTRL_REG1_G для AG и CTRL_REG1_M..5_M
 * для магнитометра.
 */

#include "board.h"
#include "i2c1.h"
#include "imu.h"
#include "stdlib.h"

static int write_reg(uint8_t addr, uint8_t reg, uint8_t value)
{
    uint8_t buf[2];
    buf[0] = reg;
    buf[1] = value;
    return i2c1_write(addr, buf, sizeof(buf));
}

static int read_vec(uint8_t addr, uint8_t reg, int16_t v[3])
{
    /* clang -Os иначе размещает буфер по нечётному адресу и
     * генерирует ldrd/ldrh, что при CCR.UNALIGN_TRP даёт UsageFault. */
    uint8_t data[6] __attribute__((aligned(2)));
    int rc = i2c1_write_read(addr, &reg, 1u, data, sizeof(data));

    if (rc != I2C1_OK) {
        return rc;
    }
    for (uint32_t i = 0u; i < 3u; i++) {
        v[i] = (int16_t)((uint16_t)data[i * 2u] |
                         ((uint16_t)data[i * 2u + 1u] << 8));
    }
    return I2C1_OK;
}

int imu_who_am_i(uint8_t *ag, uint8_t *mag)
{
    uint8_t reg = IMU_WHO_AM_I;
    int rc;

    if (ag == 0 || mag == 0) {
        return I2C1_ERR_PARAM;
    }
    rc = i2c1_write_read(IMU_AG_ADDR, &reg, 1u, ag, 1u);
    if (rc != I2C1_OK) {
        return rc;
    }
    return i2c1_write_read(IMU_MAG_ADDR, &reg, 1u, mag, 1u);
}

int imu_init(void)
{
    int rc;

    /* AG: BDU + auto-increment, 119 Hz, ±2 g, ±245 dps. */
    rc = write_reg(IMU_AG_ADDR, 0x22u, 0x44u);
    if (rc != I2C1_OK) {
        return rc;
    }
    rc = write_reg(IMU_AG_ADDR, 0x20u, 0x60u);
    if (rc != I2C1_OK) {
        return rc;
    }
    rc = write_reg(IMU_AG_ADDR, 0x10u, 0x60u);
    if (rc != I2C1_OK) {
        return rc;
    }
    rc = write_reg(IMU_AG_ADDR, 0x1Eu, 0x38u);
    if (rc != I2C1_OK) {
        return rc;
    }
    rc = write_reg(IMU_AG_ADDR, 0x1Fu, 0x38u);
    if (rc != I2C1_OK) {
        return rc;
    }

    /* Mag: continuous mode, ±4 gauss, BDU, Z high performance. */
    rc = write_reg(IMU_MAG_ADDR, 0x20u, 0xDCu);
    if (rc != I2C1_OK) {
        return rc;
    }
    rc = write_reg(IMU_MAG_ADDR, 0x21u, 0x00u);
    if (rc != I2C1_OK) {
        return rc;
    }
    rc = write_reg(IMU_MAG_ADDR, 0x22u, 0x00u);
    if (rc != I2C1_OK) {
        return rc;
    }
    rc = write_reg(IMU_MAG_ADDR, 0x23u, 0x10u);
    if (rc != I2C1_OK) {
        return rc;
    }
    rc = write_reg(IMU_MAG_ADDR, 0x24u, 0x40u);
    if (rc != I2C1_OK) {
        return rc;
    }

    delay_ms(20u);
    return I2C1_OK;
}

int imu_read_accel(int16_t v[3])
{
    return read_vec(IMU_AG_ADDR, 0x28u, v);
}

int imu_read_gyro(int16_t v[3])
{
    return read_vec(IMU_AG_ADDR, 0x18u, v);
}

int imu_read_mag(int16_t v[3])
{
    return read_vec(IMU_MAG_ADDR, 0x28u, v);
}
