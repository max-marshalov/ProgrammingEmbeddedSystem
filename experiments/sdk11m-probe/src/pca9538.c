/*
 * pca9538.c — управление сбросом OLED через PCA9538 (0x70).
 *
 * Меняем только выбранный вывод: остальные биты config/output
 * сохраняются. Это важно, потому что тот же расширитель управляет
 * другими сигналами платы.
 */

#include "board.h"
#include "i2c1.h"
#include "pca9538.h"
#include "stdlib.h"

int pca9538_read(uint8_t addr, uint8_t reg, uint8_t *value)
{
    if (value == 0) {
        return I2C1_ERR_PARAM;
    }
    return i2c1_write_read(addr, &reg, 1u, value, 1u);
}

int pca9538_write(uint8_t addr, uint8_t reg, uint8_t value)
{
    uint8_t buf[2];
    buf[0] = reg;
    buf[1] = value;
    return i2c1_write(addr, buf, sizeof(buf));
}

int pca9538_pin_output(uint8_t addr, uint8_t pin, uint8_t value)
{
    uint8_t config;
    uint8_t output;
    int rc;

    if (pin >= 8u) {
        return I2C1_ERR_PARAM;
    }

    rc = pca9538_read(addr, PCA9538_REG_CONFIG, &config);
    if (rc != I2C1_OK) {
        return rc;
    }
    config &= (uint8_t)~(1u << pin);
    rc = pca9538_write(addr, PCA9538_REG_CONFIG, config);
    if (rc != I2C1_OK) {
        return rc;
    }

    rc = pca9538_read(addr, PCA9538_REG_OUTPUT, &output);
    if (rc != I2C1_OK) {
        return rc;
    }
    if (value != 0u) {
        output |= (uint8_t)(1u << pin);
    } else {
        output &= (uint8_t)~(1u << pin);
    }
    return pca9538_write(addr, PCA9538_REG_OUTPUT, output);
}

int pca9538_reset_oled(void)
{
    int rc;

    /* Сначала отпустить reset, затем выдержать низкий уровень. */
    rc = pca9538_pin_output(PCA9538_OLED_ADDR,
                            PCA9538_OLED_RESET_PIN, 1u);
    if (rc != I2C1_OK) {
        return rc;
    }
    delay_ms(1u);

    rc = pca9538_pin_output(PCA9538_OLED_ADDR,
                            PCA9538_OLED_RESET_PIN, 0u);
    if (rc != I2C1_OK) {
        return rc;
    }
    delay_ms(2u);

    rc = pca9538_pin_output(PCA9538_OLED_ADDR,
                            PCA9538_OLED_RESET_PIN, 1u);
    if (rc != I2C1_OK) {
        return rc;
    }
    delay_ms(10u);
    return I2C1_OK;
}
