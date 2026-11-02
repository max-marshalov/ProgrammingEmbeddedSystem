/*
 * keypad.c — опрос матрицы 4x3 через PCA9538 (0x71).
 *
 * Строки P0..P3 по очереди прижимаются к земле, столбцы P4..P6
 * читаются как входы. Нажатая кнопка даёт ноль в своём столбце.
 * Никаких прерываний: шина I2C1 остаётся в одном владельце.
 */

#include "board.h"
#include "i2c1.h"
#include "keypad.h"
#include "pca9538.h"

#define KEYPAD_ROW_MASK 0x0Fu
#define KEYPAD_COL_SHIFT 4u
#define KEYPAD_SETTLE_LOOPS 2000u

static uint8_t s_addr;
static uint8_t s_saved_config;
static uint8_t s_saved_output;
static int s_ready;

static void settle(void)
{
    for (volatile uint32_t i = 0u; i < KEYPAD_SETTLE_LOOPS; i++) {
    }
}

int keypad_init(uint8_t addr)
{
    uint8_t config;
    uint8_t output;
    int rc;

    rc = pca9538_read(addr, PCA9538_REG_CONFIG, &config);
    if (rc != I2C1_OK) {
        return rc;
    }
    rc = pca9538_read(addr, PCA9538_REG_OUTPUT, &output);
    if (rc != I2C1_OK) {
        return rc;
    }

    if (s_ready == 0) {
        s_saved_config = config;
        s_saved_output = output;
        s_addr = addr;
        s_ready = 1;
    }

    /* P0..P3 — выходы, P4..P7 — входы. */
    rc = pca9538_write(addr, PCA9538_REG_CONFIG, 0xF0u);
    if (rc != I2C1_OK) {
        return rc;
    }
    /* Все строки отпущены (высокий уровень). */
    rc = pca9538_write(addr, PCA9538_REG_OUTPUT, KEYPAD_ROW_MASK);
    if (rc != I2C1_OK) {
        return rc;
    }
    settle();
    return I2C1_OK;
}

int keypad_scan(uint16_t *mask)
{
    uint16_t result = 0u;

    if (mask == 0 || s_ready == 0) {
        return I2C1_ERR_PARAM;
    }

    /*
     * Как в руководстве SDK-1.1M: выбранная строка — выход с нулём,
     * остальные строки — входы (high-Z). Если держать все строки
     * выходами, несколько одновременных нажатий могут образовывать
     * лишние пути и маскировать третью клавишу.
     */
    for (uint32_t row = 0u; row < KEYPAD_ROWS; row++) {
        uint8_t config = (uint8_t)(0xF0u | (KEYPAD_ROW_MASK &
                                           ~(1u << row)));
        uint8_t input = 0u;
        int rc = pca9538_write(s_addr, PCA9538_REG_CONFIG, config);
        if (rc != I2C1_OK) {
            return rc;
        }
        rc = pca9538_write(s_addr, PCA9538_REG_OUTPUT, 0x00u);
        if (rc != I2C1_OK) {
            return rc;
        }
        settle();

        rc = pca9538_read(s_addr, PCA9538_REG_INPUT, &input);
        if (rc != I2C1_OK) {
            return rc;
        }

        for (uint32_t col = 0u; col < KEYPAD_COLS; col++) {
            if ((input & (uint8_t)(1u << (KEYPAD_COL_SHIFT + col))) == 0u) {
                result |= (uint16_t)(1u << (row * KEYPAD_COLS + col));
            }
        }
    }

    (void)pca9538_write(s_addr, PCA9538_REG_CONFIG, 0xF0u);
    (void)pca9538_write(s_addr, PCA9538_REG_OUTPUT, KEYPAD_ROW_MASK);
    *mask = result;
    return I2C1_OK;
}

void keypad_restore(void)
{
    if (s_ready == 0) {
        return;
    }
    (void)pca9538_write(s_addr, PCA9538_REG_OUTPUT, s_saved_output);
    (void)pca9538_write(s_addr, PCA9538_REG_CONFIG, s_saved_config);
    s_ready = 0;
}
