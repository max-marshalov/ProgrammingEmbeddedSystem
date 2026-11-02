/*
 * board.h — минимум регистров Cortex-M4 и периферии SDK-1.1M (F427).
 *
 * Ни HAL, ни CMSIS: только адреса, которые нужны рантайму и пробам.
 * Адреса и биты сверены с RM0090 и vendor-проектом SDK_cLAB.
 */

#ifndef BOARD_H
#define BOARD_H

#include <stdint.h>

/* ------------------------------------------------------------------ */
/* Тактирование                                                      */
/* ------------------------------------------------------------------ */

#define HSI_VALUE 16000000u
#define HSE_VALUE 25000000u

#define RCC_BASE 0x40023800u
#define RCC_CR (*(volatile uint32_t *)(RCC_BASE + 0x00u))
#define RCC_PLLCFGR (*(volatile uint32_t *)(RCC_BASE + 0x04u))
#define RCC_CFGR (*(volatile uint32_t *)(RCC_BASE + 0x08u))
#define RCC_AHB1ENR (*(volatile uint32_t *)(RCC_BASE + 0x30u))
#define RCC_APB1ENR (*(volatile uint32_t *)(RCC_BASE + 0x40u))
#define RCC_APB2ENR (*(volatile uint32_t *)(RCC_BASE + 0x44u))
#define RCC_CSR (*(volatile uint32_t *)(RCC_BASE + 0x74u))

#define RCC_CSR_RMVF (1u << 24)
#define RCC_CSR_BORRSTF (1u << 25)
#define RCC_CSR_PINRSTF (1u << 26)
#define RCC_CSR_PORRSTF (1u << 27)
#define RCC_CSR_SFTRSTF (1u << 28)
#define RCC_CSR_IWDGRSTF (1u << 29)
#define RCC_CSR_WWDGRSTF (1u << 30)
#define RCC_CSR_LPWRRSTF (1u << 31)

#define RCC_CR_HSEON (1u << 16)
#define RCC_CR_HSERDY (1u << 17)
#define RCC_CR_PLLON (1u << 24)
#define RCC_CR_PLLRDY (1u << 25)

#define RCC_AHB1ENR_GPIOBEN (1u << 1)
#define RCC_AHB1ENR_GPIOCEN (1u << 2)
#define RCC_AHB1ENR_GPIODEN (1u << 3)
#define RCC_APB1ENR_I2C1EN (1u << 21)
#define RCC_APB2ENR_USART6EN (1u << 5)

#define FLASH_ACR (*(volatile uint32_t *)0x40023C00u)
#define FLASH_ACR_LATENCY_5WS 5u
#define FLASH_ACR_PRFTEN (1u << 8)
#define FLASH_ACR_ICEN (1u << 9)
#define FLASH_ACR_DCEN (1u << 10)

/* ------------------------------------------------------------------ */
/* GPIO                                                              */
/* ------------------------------------------------------------------ */

#define GPIOC_BASE 0x40020800u
#define GPIOC_MODER (*(volatile uint32_t *)(GPIOC_BASE + 0x00u))
#define GPIOC_OSPEEDR (*(volatile uint32_t *)(GPIOC_BASE + 0x08u))
#define GPIOC_PUPDR (*(volatile uint32_t *)(GPIOC_BASE + 0x0Cu))
#define GPIOC_IDR (*(volatile uint32_t *)(GPIOC_BASE + 0x10u))
#define GPIOC_AFR0 (*(volatile uint32_t *)(GPIOC_BASE + 0x20u))

#define GPIOD_BASE 0x40020C00u
#define GPIOD_MODER (*(volatile uint32_t *)(GPIOD_BASE + 0x00u))
#define GPIOD_OTYPER (*(volatile uint32_t *)(GPIOD_BASE + 0x04u))
#define GPIOD_OSPEEDR (*(volatile uint32_t *)(GPIOD_BASE + 0x08u))
#define GPIOD_PUPDR (*(volatile uint32_t *)(GPIOD_BASE + 0x0Cu))
#define GPIOD_IDR (*(volatile uint32_t *)(GPIOD_BASE + 0x10u))
#define GPIOD_ODR (*(volatile uint32_t *)(GPIOD_BASE + 0x14u))
#define GPIOD_BSRR (*(volatile uint32_t *)(GPIOD_BASE + 0x18u))

#define LED1_PIN 13u
#define LED2_PIN 14u
#define LED3_PIN 15u

/* ------------------------------------------------------------------ */
/* I2C1 — PB8/PB9, AF4, внешние подтяжки 10 кОм                      */
/* ------------------------------------------------------------------ */

#define GPIOB_BASE 0x40020400u
#define GPIOB_MODER (*(volatile uint32_t *)(GPIOB_BASE + 0x00u))
#define GPIOB_OTYPER (*(volatile uint32_t *)(GPIOB_BASE + 0x04u))
#define GPIOB_OSPEEDR (*(volatile uint32_t *)(GPIOB_BASE + 0x08u))
#define GPIOB_PUPDR (*(volatile uint32_t *)(GPIOB_BASE + 0x0Cu))
#define GPIOB_IDR (*(volatile uint32_t *)(GPIOB_BASE + 0x10u))
#define GPIOB_ODR (*(volatile uint32_t *)(GPIOB_BASE + 0x14u))
#define GPIOB_BSRR (*(volatile uint32_t *)(GPIOB_BASE + 0x18u))
#define GPIOB_AFRH (*(volatile uint32_t *)(GPIOB_BASE + 0x24u))

#define I2C1_BASE 0x40005400u
#define I2C1_CR1 (*(volatile uint32_t *)(I2C1_BASE + 0x00u))
#define I2C1_CR2 (*(volatile uint32_t *)(I2C1_BASE + 0x04u))
#define I2C1_OAR1 (*(volatile uint32_t *)(I2C1_BASE + 0x08u))
#define I2C1_OAR2 (*(volatile uint32_t *)(I2C1_BASE + 0x0Cu))
#define I2C1_DR (*(volatile uint32_t *)(I2C1_BASE + 0x10u))
#define I2C1_SR1 (*(volatile uint32_t *)(I2C1_BASE + 0x14u))
#define I2C1_SR2 (*(volatile uint32_t *)(I2C1_BASE + 0x18u))
#define I2C1_CCR (*(volatile uint32_t *)(I2C1_BASE + 0x1Cu))
#define I2C1_TRISE (*(volatile uint32_t *)(I2C1_BASE + 0x20u))
#define I2C1_FLTR (*(volatile uint32_t *)(I2C1_BASE + 0x24u))

#define I2C_CR1_PE (1u << 0)
#define I2C_CR1_START (1u << 8)
#define I2C_CR1_STOP (1u << 9)
#define I2C_CR1_ACK (1u << 10)
#define I2C_CR1_SWRST (1u << 15)

#define I2C_SR1_SB (1u << 0)
#define I2C_SR1_ADDR (1u << 1)
#define I2C_SR1_BTF (1u << 2)
#define I2C_SR1_STOPF (1u << 4)
#define I2C_SR1_RXNE (1u << 6)
#define I2C_SR1_TXE (1u << 7)
#define I2C_SR1_BERR (1u << 8)
#define I2C_SR1_ARLO (1u << 9)
#define I2C_SR1_AF (1u << 10)
#define I2C_SR1_OVR (1u << 11)

#define I2C_SR2_MSL (1u << 0)
#define I2C_SR2_BUSY (1u << 1)
#define I2C_SR2_TRA (1u << 2)

#define I2C_CCR_FS (1u << 15)

#define OLED_I2C_ADDR 0x3Cu
#define PCA9538_OLED_ADDR 0x70u
#define PCA9538_KEYPAD_ADDR 0x71u
#define PCA9538_OLED_RESET_PIN 0u

/* ------------------------------------------------------------------ */
/* USART6 — виртуальный COM отладчика, PC6/PC7, AF8                   */
/* ------------------------------------------------------------------ */

/* ВАЖНО: это карта USART STM32F4, а не F1/F7.
 * F4: SR 0x00, DR 0x04, BRR 0x08, CR1 0x0C, CR2 0x10, CR3 0x14.
 * F1/F7: CR1 0x00, BRR 0x04, ISR 0x1C, TDR 0x28 — сюда не подходит. */
#define USART6_BASE 0x40011400u
#define USART6_SR (*(volatile uint32_t *)(USART6_BASE + 0x00u))
#define USART6_DR (*(volatile uint32_t *)(USART6_BASE + 0x04u))
#define USART6_BRR (*(volatile uint32_t *)(USART6_BASE + 0x08u))
#define USART6_CR1 (*(volatile uint32_t *)(USART6_BASE + 0x0Cu))
#define USART6_CR2 (*(volatile uint32_t *)(USART6_BASE + 0x10u))
#define USART6_CR3 (*(volatile uint32_t *)(USART6_BASE + 0x14u))

#define USART_CR1_UE (1u << 13)
#define USART_CR1_RE (1u << 2)
#define USART_CR1_TE (1u << 3)
#define USART_SR_PE (1u << 0)
#define USART_SR_FE (1u << 1)
#define USART_SR_NE (1u << 2)
#define USART_SR_ORE (1u << 3)
#define USART_SR_RXNE (1u << 5)
#define USART_SR_TC (1u << 6)
#define USART_SR_TXE (1u << 7)

/* ------------------------------------------------------------------ */
/* EXTI / SYSCFG / NVIC — кнопка PC15 и внешние IRQ                  */
/* ------------------------------------------------------------------ */

#define SYSCFG_BASE 0x40013800u
#define SYSCFG_EXTICR4 (*(volatile uint32_t *)(SYSCFG_BASE + 0x14u))

#define EXTI_BASE 0x40013C00u
#define EXTI_IMR (*(volatile uint32_t *)(EXTI_BASE + 0x00u))
#define EXTI_EMR (*(volatile uint32_t *)(EXTI_BASE + 0x04u))
#define EXTI_RTSR (*(volatile uint32_t *)(EXTI_BASE + 0x08u))
#define EXTI_FTSR (*(volatile uint32_t *)(EXTI_BASE + 0x0Cu))
#define EXTI_SWIER (*(volatile uint32_t *)(EXTI_BASE + 0x10u))
#define EXTI_PR (*(volatile uint32_t *)(EXTI_BASE + 0x14u))

#define NVIC_ISER1 (*(volatile uint32_t *)0xE000E104u)
#define NVIC_ICER1 (*(volatile uint32_t *)0xE000E184u)
#define NVIC_IPR10 (*(volatile uint32_t *)0xE000E428u)

#define RCC_APB2ENR_SYSCFGEN (1u << 14)
#define EXTI15_10_IRQN 40u
#define BUTTON_PIN 15u

/* ------------------------------------------------------------------ */
/* Cortex-M4: системный контроллер, DWT, SysTick                     */
/* ------------------------------------------------------------------ */

#define SCB_VTOR (*(volatile uint32_t *)0xE000ED08u)
#define SCB_CPACR (*(volatile uint32_t *)0xE000ED88u)
#define SCB_AIRCR (*(volatile uint32_t *)0xE000ED0Cu)
#define SCB_CCR (*(volatile uint32_t *)0xE000ED14u)
#define SCB_SHCSR (*(volatile uint32_t *)0xE000ED24u)
#define SCB_CFSR (*(volatile uint32_t *)0xE000ED28u)
#define SCB_HFSR (*(volatile uint32_t *)0xE000ED2Cu)
#define SCB_MMFAR (*(volatile uint32_t *)0xE000ED34u)
#define SCB_BFAR (*(volatile uint32_t *)0xE000ED38u)

#define SCB_AIRCR_VECTRESET (0x05FA0004u)
#define SCB_CCR_UNALIGN_TRP (1u << 3)
#define SCB_SHCSR_MEMFAULTENA (1u << 16)
#define SCB_SHCSR_BUSFAULTENA (1u << 17)
#define SCB_SHCSR_USGFAULTENA (1u << 18)

#define DWT_CTRL (*(volatile uint32_t *)0xE0001000u)
#define DWT_CYCCNT (*(volatile uint32_t *)0xE0001004u)
#define DEMCR (*(volatile uint32_t *)0xE000EDFCu)
#define DEMCR_TRCENA (1u << 24)
#define DWT_CTRL_CYCCNTENA (1u << 0)

#define SYST_CSR (*(volatile uint32_t *)0xE000E010u)
#define SYST_RVR (*(volatile uint32_t *)0xE000E014u)
#define SYST_CVR (*(volatile uint32_t *)0xE000E018u)
#define SYST_CSR_ENABLE (1u << 0)
#define SYST_CSR_TICKINT (1u << 1)
#define SYST_CSR_CLKSOURCE (1u << 2)
#define SYST_CSR_COUNTFLAG (1u << 16)

/* ------------------------------------------------------------------ */
/* Идентификация                                                     */
/* ------------------------------------------------------------------ */

#define DBGMCU_IDCODE (*(volatile uint32_t *)0xE0042000u)
#define FLASH_SIZE_REG (*(volatile uint16_t *)0x1FFF7A22u)
#define UID0 (*(volatile uint32_t *)0x1FFF7A10u)
#define UID1 (*(volatile uint32_t *)0x1FFF7A14u)
#define UID2 (*(volatile uint32_t *)0x1FFF7A18u)

/* ------------------------------------------------------------------ */
/* API                                                               */
/* ------------------------------------------------------------------ */

void board_init(void);
void board_clear_fault_flags(void);
void board_system_reset(void);
void led_init(void);
void led(uint32_t id, int on);
uint32_t board_cycles(void);
uint32_t board_micros(void);
void board_dwt_enable(void);
void board_dwt_reset(void);
void board_dwt_disable(void);

extern volatile uint32_t g_systick_ticks;

#endif
