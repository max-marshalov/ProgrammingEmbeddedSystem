# sdk11m-probe — автономные пробы на SDK-1.1M (STM32F427VIT6).
#
# Примеры:
#   make PROFILE=ram427 CLOCK=hsi16 PROBE=01_clock_ab
#   make PROFILE=ram427 CLOCK=pll168 PROBE=01_clock_ab
#   make PROFILE=ram427 CLOCK=reset PROBE=00_identity
#   make PROFILE=flash427 CLOCK=pll168 PROBE=00_identity
#
# PROFILE выбирает компоновку (ld/<profile>.ld), CLOCK — реализацию
# clock_init() (src/clock_<clock>.c), PROBE — файл src/probes/<probe>.c.

CC      = clang
LD      = ld.lld
OBJCOPY = llvm-objcopy
SIZE    = llvm-size

PROFILE ?= ram427
CLOCK   ?= reset
PROBE   ?= 00_identity

BUILD := build/$(PROFILE)-$(CLOCK)-$(PROBE)
TARGET := $(BUILD)/image

SRCS := \
	src/startup_vectors.S \
	src/startup.c \
	src/board.c \
	src/delay.c \
	src/print.c \
	src/uart6.c \
	src/trace.c \
	src/faults.c \
	src/crc32.c \
	src/i2c1.c \
	src/pca9538.c \
	src/keypad.c \
	src/rtc.c \
	src/imu.c \
	src/oled.c \
	src/main.c \
	src/clock.c \
	src/clock_$(CLOCK).c \
	src/probes/$(PROBE).c

OBJS := $(SRCS:%.c=$(BUILD)/%.o)
OBJS := $(OBJS:%.S=$(BUILD)/%.o)

DEFS := -DPROFILE_NAME=\"$(PROFILE)\" \
        -DCLOCK_NAME=\"$(CLOCK)\" \
        -DPROBE_NAME=\"$(PROBE)\"

CFLAGS := --target=armv7em-none-eabihf -mcpu=cortex-m4 -mthumb \
	-mfpu=fpv4-sp-d16 -mfloat-abi=hard -std=c11 -Os -g -gdwarf-4 \
	-ffreestanding -fno-builtin -fno-common -fno-strict-aliasing \
	-ffunction-sections -fdata-sections -Wall -Wextra -Werror \
	-Iinclude $(DEFS)

LDFLAGS := -T ld/$(PROFILE).ld -Map $(BUILD)/image.map --gc-sections

.PHONY: all clean size flash openocd

all: $(TARGET).bin $(TARGET).elf

$(BUILD)/%.o: %.c
	@mkdir -p $(dir $@)
	$(CC) $(CFLAGS) -c $< -o $@

$(BUILD)/%.o: %.S
	@mkdir -p $(dir $@)
	$(CC) $(CFLAGS) -c $< -o $@

$(TARGET).elf: $(OBJS) ld/$(PROFILE).ld
	@mkdir -p $(dir $@)
	$(LD) $(LDFLAGS) -o $@ $(OBJS)

$(TARGET).bin: $(TARGET).elf
	$(OBJCOPY) -O binary $< $@

size: $(TARGET).elf
	$(SIZE) $<

flash: $(TARGET).bin
	openocd -f openocd/sdk11m-f427.cfg \
		-c "program $< 0x08000000 verify reset exit"

openocd:
	openocd -f openocd/sdk11m-f427.cfg

clean:
	rm -rf build
