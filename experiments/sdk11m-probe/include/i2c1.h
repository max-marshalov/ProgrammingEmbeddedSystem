#ifndef I2C1_H
#define I2C1_H

#include <stdint.h>

#define I2C1_OK 0
#define I2C1_ERR_PARAM 1
#define I2C1_ERR_TIMEOUT 2
#define I2C1_ERR_ADDR 3
#define I2C1_ERR_DATA 4
#define I2C1_ERR_BUS 5
#define I2C1_ERR_ARLO 6

/* addr — 7-битный адрес, как в datasheet (0x3C, 0x70, 0x71). */
int i2c1_init(uint32_t pclk1, uint32_t hz);
int i2c1_probe(uint8_t addr);
int i2c1_write(uint8_t addr, const uint8_t *data, uint32_t len);
int i2c1_read(uint8_t addr, uint8_t *data, uint32_t len);
int i2c1_write_read(uint8_t addr,
                    const uint8_t *wr, uint32_t wlen,
                    uint8_t *rd, uint32_t rlen);
int i2c1_last_error(void);
uint32_t i2c1_speed_hz(void);

#endif
