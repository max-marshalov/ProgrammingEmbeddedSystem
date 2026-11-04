#ifndef KEYPAD_H
#define KEYPAD_H

#include <stdint.h>

#define KEYPAD_ROWS 4u
#define KEYPAD_COLS 3u
#define KEYPAD_KEY_COUNT (KEYPAD_ROWS * KEYPAD_COLS)

/*
 * Клавиатура подключена к PCA9538 по адресу 0x71:
 *   P0..P3 — строки (выходы, активный низкий уровень),
 *   P4..P6 — столбцы (входы с подтяжкой),
 *   P7    — не используется.
 *
 * keypad_init() запоминает исходные config/output и переводит
 * строки в выходы. keypad_restore() возвращает исходное состояние.
 * Все функции возвращают I2C1_OK или код ошибки i2c1.h.
 */
int keypad_init(uint8_t addr);
int keypad_scan(uint16_t *mask);
void keypad_restore(void);

#endif
