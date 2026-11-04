#ifndef PCA9538_H
#define PCA9538_H

#include <stdint.h>

#define PCA9538_REG_INPUT 0x00u
#define PCA9538_REG_OUTPUT 0x01u
#define PCA9538_REG_POLARITY 0x02u
#define PCA9538_REG_CONFIG 0x03u

int pca9538_read(uint8_t addr, uint8_t reg, uint8_t *value);
int pca9538_write(uint8_t addr, uint8_t reg, uint8_t value);
int pca9538_pin_output(uint8_t addr, uint8_t pin, uint8_t value);
int pca9538_reset_oled(void);

#endif
