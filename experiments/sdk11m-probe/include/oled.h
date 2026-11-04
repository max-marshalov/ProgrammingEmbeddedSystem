#ifndef OLED_H
#define OLED_H

#include <stdint.h>

#define OLED_WIDTH 128u
#define OLED_HEIGHT 64u
#define OLED_PAGES 8u
#define OLED_FB_SIZE (OLED_WIDTH * OLED_PAGES)

int oled_init(void);
void oled_clear(void);
void oled_fill(uint8_t pattern);
void oled_pixel(uint32_t x, uint32_t y, int on);
void oled_text(uint32_t x, uint32_t y, const char *text);
int oled_flush(void);

extern uint8_t g_oled_fb[OLED_FB_SIZE];

#endif
