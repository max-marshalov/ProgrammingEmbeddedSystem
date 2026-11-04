/*
 * i2c1.c — минимальный polled master для I2C1 (PB8/PB9, AF4).
 *
 * Ни HAL, ни прерываний: сканеру и OLED нужен толькоmaster TX/RX
 * с таймаутами. Адреса передаются 7-битными, как в datasheet.
 */

#include "board.h"
#include "i2c1.h"

#define I2C_TIMEOUT 500000u

static uint32_t s_error;
static uint32_t s_speed;

static void set_error(uint32_t error)
{
    if (s_error == I2C1_OK) {
        s_error = error;
    }
}

static int wait_set(volatile uint32_t *reg, uint32_t mask, uint32_t timeout)
{
    while ((*reg & mask) == 0u) {
        if (--timeout == 0u) {
            return 0;
        }
    }
    return 1;
}

static int wait_clear(volatile uint32_t *reg, uint32_t mask, uint32_t timeout)
{
    while ((*reg & mask) != 0u) {
        if (--timeout == 0u) {
            return 0;
        }
    }
    return 1;
}

static int wait_any(volatile uint32_t *reg, uint32_t mask, uint32_t timeout)
{
    while ((*reg & mask) == 0u) {
        if (--timeout == 0u) {
            return 0;
        }
    }
    return 1;
}

static void clear_af(void)
{
    I2C1_SR1 &= ~I2C_SR1_AF;
}

static void check_bus_errors(void)
{
    uint32_t sr = I2C1_SR1;
    if ((sr & I2C_SR1_BERR) != 0u) {
        I2C1_SR1 &= ~I2C_SR1_BERR;
        set_error(I2C1_ERR_BUS);
    }
    if ((sr & I2C_SR1_ARLO) != 0u) {
        I2C1_SR1 &= ~I2C_SR1_ARLO;
        set_error(I2C1_ERR_ARLO);
    }
    if ((sr & I2C_SR1_OVR) != 0u) {
        I2C1_SR1 &= ~I2C_SR1_OVR;
        set_error(I2C1_ERR_BUS);
    }
}

static void bus_stop(void)
{
    I2C1_CR1 |= I2C_CR1_STOP;
    (void)wait_clear(&I2C1_SR2, I2C_SR2_BUSY, I2C_TIMEOUT);
}

static int bus_idle(void)
{
    if ((I2C1_SR2 & I2C_SR2_BUSY) == 0u) {
        return 1;
    }
    if (wait_clear(&I2C1_SR2, I2C_SR2_BUSY, I2C_TIMEOUT)) {
        return 1;
    }
    set_error(I2C1_ERR_TIMEOUT);
    return 0;
}

static int bus_start(void)
{
    if (!bus_idle()) {
        return 0;
    }
    /* После чтения ACK снимается на последнем байте; перед новым
     * START его нужно вернуть, иначе следующий приём идёт без ACK. */
    I2C1_CR1 |= I2C_CR1_ACK;
    I2C1_CR1 |= I2C_CR1_START;
    if (!wait_set(&I2C1_SR1, I2C_SR1_SB, I2C_TIMEOUT)) {
        set_error(I2C1_ERR_TIMEOUT);
        return 0;
    }
    return 1;
}

static void gpio_af(void)
{
    /* PB8/PB9: AF4, open-drain, высокий speed, без внутренних
     * подтяжек — на плате стоят внешние 10 кОм. */
    GPIOB_MODER = (GPIOB_MODER & ~(0xFu << 16)) | (0xAu << 16);
    GPIOB_OTYPER |= (1u << 8) | (1u << 9);
    GPIOB_OSPEEDR |= (0xFu << 16);
    GPIOB_PUPDR &= ~(0xFu << 16);
    GPIOB_AFRH = (GPIOB_AFRH & ~0xFFu) | 0x44u;
}

static void gpio_open_drain(void)
{
    GPIOB_MODER = (GPIOB_MODER & ~(0xFu << 16)) | (0x5u << 16);
    GPIOB_OTYPER |= (1u << 8) | (1u << 9);
    GPIOB_PUPDR &= ~(0xFu << 16);
}

static void delay_short(void)
{
    for (volatile uint32_t i = 0u; i < 80u; i++) {
    }
}

/*
 * Если slave удерживает SDA, девять тактов SCL обычно освобождают
 * шину. После этого формируется STOP и пины возвращаются в AF4.
 */
static void bus_recover(void)
{
    I2C1_CR1 &= ~I2C_CR1_PE;
    gpio_open_drain();

    GPIOB_BSRR = (1u << 8) | (1u << 9);
    for (uint32_t i = 0u; i < 9u; i++) {
        GPIOB_BSRR = 1u << (8u + 16u);
        delay_short();
        GPIOB_BSRR = 1u << 8;
        delay_short();
    }

    /* STOP: SDA низкий при высоком SCL, затем SDA высокий. */
    GPIOB_BSRR = 1u << (9u + 16u);
    delay_short();
    GPIOB_BSRR = 1u << 8;
    delay_short();
    GPIOB_BSRR = 1u << 9;
    delay_short();

    gpio_af();
}

int i2c1_init(uint32_t pclk1, uint32_t hz)
{
    uint32_t ccr;
    uint32_t trise;

    s_error = I2C1_OK;
    s_speed = hz;

    if (pclk1 == 0u || hz == 0u) {
        set_error(I2C1_ERR_PARAM);
        return I2C1_ERR_PARAM;
    }

    RCC_AHB1ENR |= RCC_AHB1ENR_GPIOBEN;
    RCC_APB1ENR |= RCC_APB1ENR_I2C1EN;

    gpio_af();

    /* После сброса/зависшей шины полезно освободить линии. */
    if ((I2C1_SR2 & I2C_SR2_BUSY) != 0u) {
        bus_recover();
    }

    I2C1_CR1 &= ~I2C_CR1_PE;
    I2C1_CR1 |= I2C_CR1_SWRST;
    for (volatile uint32_t i = 0u; i < 100u; i++) {
    }
    I2C1_CR1 &= ~I2C_CR1_SWRST;

    I2C1_CR2 = pclk1 / 1000000u;
    I2C1_OAR1 = 0u;
    I2C1_OAR2 = 0u;
    I2C1_FLTR = 0u;

    if (hz <= 100000u) {
        ccr = (pclk1 + hz) / (2u * hz);
        trise = (pclk1 / 1000000u) + 1u;
    } else {
        ccr = (pclk1 + (3u * hz) / 2u) / (3u * hz);
        trise = ((pclk1 / 1000000u) * 3u) / 10u + 1u;
        ccr |= I2C_CCR_FS;
    }

    I2C1_CCR = ccr;
    I2C1_TRISE = trise;
    I2C1_CR1 = I2C_CR1_PE | I2C_CR1_ACK;

    if (!bus_idle()) {
        return I2C1_ERR_TIMEOUT;
    }
    return I2C1_OK;
}

int i2c1_last_error(void)
{
    return (int)s_error;
}

uint32_t i2c1_speed_hz(void)
{
    return s_speed;
}

int i2c1_probe(uint8_t addr)
{
    s_error = I2C1_OK;
    if (!bus_start()) {
        return 0;
    }

    I2C1_DR = (uint32_t)addr << 1;
    if (!wait_any(&I2C1_SR1, I2C_SR1_ADDR | I2C_SR1_AF, I2C_TIMEOUT)) {
        set_error(I2C1_ERR_TIMEOUT);
        bus_stop();
        return 0;
    }

    if ((I2C1_SR1 & I2C_SR1_AF) != 0u) {
        clear_af();
        set_error(I2C1_ERR_ADDR);
        bus_stop();
        return 0;
    }

    (void)I2C1_SR2;
    bus_stop();
    check_bus_errors();
    return (s_error == I2C1_OK) ? 1 : 0;
}

int i2c1_write(uint8_t addr, const uint8_t *data, uint32_t len)
{
    s_error = I2C1_OK;
    if (data == 0 || len == 0u) {
        set_error(I2C1_ERR_PARAM);
        return I2C1_ERR_PARAM;
    }
    if (!bus_start()) {
        return (int)s_error;
    }

    I2C1_DR = (uint32_t)addr << 1;
    if (!wait_any(&I2C1_SR1, I2C_SR1_ADDR | I2C_SR1_AF, I2C_TIMEOUT)) {
        set_error(I2C1_ERR_TIMEOUT);
        bus_stop();
        return (int)s_error;
    }
    if ((I2C1_SR1 & I2C_SR1_AF) != 0u) {
        clear_af();
        set_error(I2C1_ERR_ADDR);
        bus_stop();
        return (int)s_error;
    }

    (void)I2C1_SR2;

    for (uint32_t i = 0u; i < len; i++) {
        if (!wait_set(&I2C1_SR1, I2C_SR1_TXE, I2C_TIMEOUT)) {
            set_error(I2C1_ERR_TIMEOUT);
            bus_stop();
            return (int)s_error;
        }
        I2C1_DR = data[i];
        if (i + 1u == len) {
            if (!wait_set(&I2C1_SR1, I2C_SR1_BTF, I2C_TIMEOUT)) {
                set_error(I2C1_ERR_TIMEOUT);
                bus_stop();
                return (int)s_error;
            }
        }
    }

    if ((I2C1_SR1 & I2C_SR1_AF) != 0u) {
        clear_af();
        set_error(I2C1_ERR_DATA);
    }
    bus_stop();
    check_bus_errors();
    return (int)s_error;
}

int i2c1_read(uint8_t addr, uint8_t *data, uint32_t len)
{
    s_error = I2C1_OK;
    if (data == 0 || len == 0u) {
        set_error(I2C1_ERR_PARAM);
        return I2C1_ERR_PARAM;
    }
    if (!bus_start()) {
        return (int)s_error;
    }

    I2C1_DR = ((uint32_t)addr << 1) | 1u;
    if (!wait_any(&I2C1_SR1, I2C_SR1_ADDR | I2C_SR1_AF, I2C_TIMEOUT)) {
        set_error(I2C1_ERR_TIMEOUT);
        bus_stop();
        return (int)s_error;
    }
    if ((I2C1_SR1 & I2C_SR1_AF) != 0u) {
        clear_af();
        set_error(I2C1_ERR_ADDR);
        bus_stop();
        return (int)s_error;
    }

    (void)I2C1_SR2;

    for (uint32_t i = 0u; i < len; i++) {
        if (i + 1u == len) {
            I2C1_CR1 &= ~I2C_CR1_ACK;
            I2C1_CR1 |= I2C_CR1_STOP;
        }
        if (!wait_set(&I2C1_SR1, I2C_SR1_RXNE, I2C_TIMEOUT)) {
            set_error(I2C1_ERR_TIMEOUT);
            bus_stop();
            return (int)s_error;
        }
        data[i] = (uint8_t)I2C1_DR;
    }

    (void)wait_clear(&I2C1_SR2, I2C_SR2_BUSY, I2C_TIMEOUT);
    check_bus_errors();
    return (int)s_error;
}

int i2c1_write_read(uint8_t addr,
                    const uint8_t *wr, uint32_t wlen,
                    uint8_t *rd, uint32_t rlen)
{
    s_error = I2C1_OK;
    if (wr == 0 || wlen == 0u || rd == 0 || rlen == 0u) {
        set_error(I2C1_ERR_PARAM);
        return I2C1_ERR_PARAM;
    }
    if (!bus_start()) {
        return (int)s_error;
    }

    I2C1_DR = (uint32_t)addr << 1;
    if (!wait_any(&I2C1_SR1, I2C_SR1_ADDR | I2C_SR1_AF, I2C_TIMEOUT)) {
        set_error(I2C1_ERR_TIMEOUT);
        bus_stop();
        return (int)s_error;
    }
    if ((I2C1_SR1 & I2C_SR1_AF) != 0u) {
        clear_af();
        set_error(I2C1_ERR_ADDR);
        bus_stop();
        return (int)s_error;
    }

    (void)I2C1_SR2;

    for (uint32_t i = 0u; i < wlen; i++) {
        if (!wait_set(&I2C1_SR1, I2C_SR1_TXE, I2C_TIMEOUT)) {
            set_error(I2C1_ERR_TIMEOUT);
            bus_stop();
            return (int)s_error;
        }
        I2C1_DR = wr[i];
    }
    if (!wait_set(&I2C1_SR1, I2C_SR1_BTF, I2C_TIMEOUT)) {
        set_error(I2C1_ERR_TIMEOUT);
        bus_stop();
        return (int)s_error;
    }

    /* Repeated START без STOP. */
    I2C1_CR1 |= I2C_CR1_START;
    if (!wait_set(&I2C1_SR1, I2C_SR1_SB, I2C_TIMEOUT)) {
        set_error(I2C1_ERR_TIMEOUT);
        bus_stop();
        return (int)s_error;
    }

    I2C1_DR = ((uint32_t)addr << 1) | 1u;
    if (!wait_any(&I2C1_SR1, I2C_SR1_ADDR | I2C_SR1_AF, I2C_TIMEOUT)) {
        set_error(I2C1_ERR_TIMEOUT);
        bus_stop();
        return (int)s_error;
    }
    if ((I2C1_SR1 & I2C_SR1_AF) != 0u) {
        clear_af();
        set_error(I2C1_ERR_ADDR);
        bus_stop();
        return (int)s_error;
    }

    (void)I2C1_SR2;

    for (uint32_t i = 0u; i < rlen; i++) {
        if (i + 1u == rlen) {
            I2C1_CR1 &= ~I2C_CR1_ACK;
            I2C1_CR1 |= I2C_CR1_STOP;
        }
        if (!wait_set(&I2C1_SR1, I2C_SR1_RXNE, I2C_TIMEOUT)) {
            set_error(I2C1_ERR_TIMEOUT);
            bus_stop();
            return (int)s_error;
        }
        rd[i] = (uint8_t)I2C1_DR;
    }

    (void)wait_clear(&I2C1_SR2, I2C_SR2_BUSY, I2C_TIMEOUT);
    check_bus_errors();
    return (int)s_error;
}
