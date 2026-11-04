/*
 * uart6.c — polled USART6 на PC6/PC7 (AF8), виртуальный COM SDK-1.1M.
 *
 * Скорость считается от фактического APB2, поэтому один и тот же
 * драйвер работает и на HSI 16 МГц, и на PLL 168 МГц (APB2 84 МГц).
 */

#include "board.h"
#include "uart6.h"

static int s_ready;

int uart_ready(void)
{
    return s_ready;
}

void uart_init(uint32_t pclk2, uint32_t baud)
{
    if (pclk2 == 0u || baud == 0u) {
        s_ready = 0;
        return;
    }

    RCC_AHB1ENR |= RCC_AHB1ENR_GPIOCEN;
    RCC_APB2ENR |= RCC_APB2ENR_USART6EN;

    /* PC6/PC7 -> AF8, высокий speed, RX pull-up. */
    GPIOC_MODER = (GPIOC_MODER & ~(0xFu << 12)) | (0xAu << 12);
    GPIOC_OSPEEDR |= (0xFu << 12);
    GPIOC_PUPDR = (GPIOC_PUPDR & ~(0xFu << 12)) | (0x4u << 12);
    GPIOC_AFR0 = (GPIOC_AFR0 & ~(0xFFu << 24)) | (0x88u << 24);

    USART6_CR1 = 0u;
    USART6_CR2 = 0u;
    USART6_CR3 = 0u;

    /* BRR — фиксированная точка 1/16 бита: fCK/baud округлённое. */
    USART6_BRR = (pclk2 + baud / 2u) / baud;
    USART6_CR1 = USART_CR1_UE | USART_CR1_TE | USART_CR1_RE;

    s_ready = 1;
}

void uart_putc(char c)
{
    if (!s_ready) {
        return;
    }
    while ((USART6_SR & USART_SR_TXE) == 0u) {
    }
    USART6_DR = (uint8_t)c;
}

void uart_puts(const char *s)
{
    while (*s != '\0') {
        uart_putc(*s++);
    }
}

void uart_put_u32(uint32_t v)
{
    char buf[10];
    uint32_t n = 0u;

    if (v == 0u) {
        uart_putc('0');
        return;
    }
    while (v != 0u && n < sizeof(buf)) {
        buf[n++] = (char)('0' + (v % 10u));
        v /= 10u;
    }
    while (n > 0u) {
        uart_putc(buf[--n]);
    }
}

void uart_put_hex32(uint32_t v)
{
    static const char hex[] = "0123456789abcdef";
    for (int shift = 28; shift >= 0; shift -= 4) {
        uart_putc(hex[(v >> (uint32_t)shift) & 0xFu]);
    }
}

void uart_flush(void)
{
    if (!s_ready) {
        return;
    }
    while ((USART6_SR & USART_SR_TC) == 0u) {
    }
}

uint32_t uart_rx_status(void)
{
    if (!s_ready) {
        return 0u;
    }
    return USART6_SR;
}

int uart_rx_ready(void)
{
    return s_ready && ((USART6_SR & USART_SR_RXNE) != 0u);
}

int uart_rx_get(void)
{
    if (!s_ready || (USART6_SR & USART_SR_RXNE) == 0u) {
        return -1;
    }
    return (int)(USART6_DR & 0xFFu);
}
