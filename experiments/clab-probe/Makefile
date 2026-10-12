# Makefile — сборка тестовых образов для ITMO.cLab.
#
# Смысл: тот же путь, которым пойдёт будущий компилятор luch
# (docs/toolchain.md), чтобы скрипт линковки и флаги проверялись
# заранее, а не на этапе интеграции.
#
#   clang  ->  ll (LLVM IR, не используется)
#   ld.lld ->  elf (с DWARF)
#   llvm-objcopy -> bin
#
# Сборка без HAL и без libc. Ни STM32CubeIDE, ни arm-none-eabi-gcc
# в проекте нет намеренно — это и есть проверка гипотезы H1.
#
# Примеры:
#   make clab PROBE=1        собрать образ для cLab
#   make run  PROBE=1        собрать и прогнать в QEMU
#   make decode PROBE=1      показать, что окажется в интерфейсе cLab
#   make all-probes          собрать все пробы
#   make clean

PROBE      ?= 01
PROFILE    ?= clab

# --------------------------------------------------------------------
# Тулчейн
# --------------------------------------------------------------------

CLANG      := clang
LLD        := ld.lld
OBJCOPY    := llvm-objcopy
SIZE       := llvm-size
OBJDUMP    := llvm-objdump
DWARFDUMP  := llvm-dwarfdump

TARGET     := --target=armv7em-none-eabihf
CPU        := -mcpu=cortex-m4 -mthumb

# Важно: для armv7em-none-eabi clang по умолчанию ставит
# -mfloat-abi=soft, потому что у голого triple нет FPU.
# У STM32F407 FPU есть, и эталонный проект собран с fpv4-sp-d16.
# Без этих флагов ABI рантайма не совпадёт с железом.
FP         := -mfpu=fpv4-sp-d16 -mfloat-abi=hard

# --------------------------------------------------------------------
# Выбор пробы. Идёт до CFLAGS: переменная PROBE_HEADER подставляется
# через := и должна быть уже определена.
# --------------------------------------------------------------------

# PROBE можно задать и номером ("02"), и полным именем ("02_timing").
PROBE_NAMES := 01_smoke 02_timing 03_irq_leds 04_limits \
               05_stop_variants 06_error_paths 07_size_sweep 13_freq

PROBE_FILE := $(filter $(PROBE)_%,$(PROBE_NAMES))
ifeq ($(PROBE_FILE),)
  PROBE_FILE := $(filter $(PROBE)%,$(PROBE_NAMES))
endif
ifeq ($(PROBE_FILE),)
  $(error Неизвестный PROBE='$(PROBE)'. Доступны: $(PROBE_NAMES))
endif

# Дополнительные флажки выбора поведения пробы:
#   EXTRA=-DSTOP_VARIANT=3   проба 05, вариант останова (1..4)
#   EXTRA=-DFAULT_STOP=1     проба 06, останов из обработчика ошибки
#   EXTRA=-DFILL_N=2500      проба 07, сколько записей трассы
#   EXTRA=-DFREQ_CYCLES=1.5e8  проба 13, сколько тактов ждать
EXTRA ?=

CFLAGS := $(TARGET) $(CPU) $(FP) \
          -std=c11 -Os -g -gdwarf-4 \
          -ffreestanding -fno-builtin -fno-common -fno-strict-aliasing \
          -ffunction-sections -fdata-sections \
          -Wall -Wextra -Werror \
          -Iinclude -I. -DPROBE_HEADER=\"probes/$(PROBE_FILE).h\" $(EXTRA)

# У каждой пробы свой каталог сборки: тело программы разное, а
# объектные файлы общие пришлось бы пересобирать при каждом
# переключении, и make счёл бы их актуальными.
BUILD := build/$(PROBE_FILE)

# Раскрытие отложенное (один знак =), а не немедленное (:=).
# Причина: профиль выбирается целевой переменной (`flash: PROFILE := flash`),
# а она действует только при выполнении правила. При := подстановка
# $(PROFILE) произошла бы при чтении Makefile, когда ещё стоит clab,
# и цель flash тихо собрала бы образ по скрипту clab.ld.
LDFLAGS = -T ld/$(PROFILE).ld \
          --gc-sections \
          -Map=$(BUILD)/probe.map

# --------------------------------------------------------------------
# Файлы
# --------------------------------------------------------------------

SRCS   := $(wildcard src/*.c)
ASRCS  := $(wildcard src/*.S)
OBJS   := $(patsubst src/%.c,$(BUILD)/%.o,$(SRCS)) \
          $(patsubst src/%.S,$(BUILD)/%.o,$(ASRCS))
DEPS   := $(OBJS:.o=.d)

# Флажок отпечатка.
#
# make пересобирает объект, только если изменились исходники или
# заголовки. Флаги компиляции в зависимости не входят, и смена
# EXTRA молча использовала бы старые объекты: make считал бы их
# актуальными. Именно так вышло с -DFILL_N=3000 — проба молча
# выполнилась со значением 2000 из предыдущей сборки.
#
# Отпечаток хранит точную строку флагов; при её изменении все
# объекты пересобираются заново.
CFLAGS_STAMP := $(BUILD)/.cflags.stamp
$(BUILD)/.cflags.stamp: FORCE | $(BUILD)
	@if [ "$$(cat $@ 2>/dev/null)" != "$(CFLAGS) $(EXTRA)" ]; then \
	  echo "$(CFLAGS) $(EXTRA)" > $@; \
	  rm -f $(BUILD)/*.o $(BUILD)/*.d; \
	fi

FORCE:

$(OBJS): $(CFLAGS_STAMP)

BIN := $(BUILD)/probe.bin
ELF := $(BUILD)/probe.elf

# --------------------------------------------------------------------
# Правила
# --------------------------------------------------------------------

.PHONY: all clab qemu flash run run-all inspect size clean all-probes check help

all: clab

clab:    PROFILE := clab
qemu:    PROFILE := qemu
flash:   PROFILE := flash

clab qemu flash: $(BIN)

$(BUILD)/%.o: src/%.c | $(BUILD)
	$(CLANG) $(CFLAGS) -MMD -MP -c $< -o $@

$(BUILD)/%.o: src/%.S | $(BUILD)
	$(CLANG) $(CFLAGS) -c $< -o $@

$(BUILD):
	@mkdir -p $(BUILD)

$(ELF): $(OBJS) ld/$(PROFILE).ld
	$(LLD) $(LDFLAGS) $(OBJS) -o $@

$(BIN): $(ELF)
	$(OBJCOPY) -O binary $(ELF) $(BIN)
	@echo "--- образ ---"
	@$(SIZE) -A $(ELF) | grep -E 'isr_vector|\.text|\.rodata|\.data|\.bss'
	@echo "размер .bin: $$(stat -c%s $(BIN)) байт"

size: $(ELF)
	@$(SIZE) $(ELF)

# DWARF должен содержать номера строк — это проверка R22
$(BUILD)/dwarfdump.txt: $(ELF)
	$(DWARFDUMP) --debug-line $(ELF) > $@

check: $(BUILD)/dwarfdump.txt
	@grep -c '\.luch\|\.c' $(BUILD)/dwarfdump.txt >/dev/null \
	  && echo "DWARF: таблица строк есть"

# --- QEMU -----------------------------------------------------------
# Профиль qemu собирается отдельно от clab: в нём включён PARK —
# точка остановки в конце SDK_TRACE_Stop, нужная для чтения CCM.
# QEMU не моделирует VECTRESET осмысленно, а после сброса буферы
# обнулились бы и читать было бы нечего.
QEMU_BUILD := build/qemu-$(PROBE_FILE)

qemu: CFLAGS += -DPARK

# BUILD передаётся из командной строки, а не через `qemu: BUILD = ...`:
# OBJS и LDFLAGS разворачиваются оператором := ещё на этапе чтения
# Makefile, и к тому моменту целевая переменная ещё не действует.
run:
	@$(MAKE) --no-print-directory qemu PROBE=$(PROBE) EXTRA="$(EXTRA)" \
	  BUILD=$(QEMU_BUILD)
	tools/run_qemu.sh $(QEMU_BUILD)/probe.bin $(QEMU_BUILD)/probe.elf

# --- офлайн-разбор ---------------------------------------------------
# Статический разбор образа: адрес загрузки, таблица векторов, размер.
inspect: $(BIN)
	uv run tools/clab_decode.py $(BIN) --source image

all-probes:
	@for p in $(PROBE_NAMES); do \
	  $(MAKE) --no-print-directory PROBE=$$p clab || exit 1; \
	done
	@echo "--- все пробы собраны ---"

# Полный прогон всех проб в QEMU.
#
# Проба 06 выделена в ожидаемый сбой: она заканчивается в обработчике
# HardFault до SDK_TRACE_Stop, поэтому сумму считать некому и код
# возврата всегда 2. Это не дефект сборки, а предмет проверки H8 —
# сможет ли сервис прочитать трассу у программы, остановленной на
# BKPT. Если вычтем её из результата, все остальные пробы обязаны
# проходить с кодом 0.
#
# Проба 13 в QEMU не завершается по другой причине: область DWT
# не смоделирована, board_cycles() всегда возвращает 0, и цикл
# ожидания не выходит. Проба адресована только стенду.
EXPECTED_FAIL := 06_error_paths 13_freq

run-all:
	@rc=0; \
	for p in $(PROBE_NAMES); do \
	  $(MAKE) --no-print-directory run PROBE=$$p >/dev/null 2>&1; \
	  code=$$?; \
	  pkill -x qemu-system-arm 2>/dev/null || true; \
	  printf '%-20s ' "$$p"; \
	  # Проверка по списку, а не строгое равенство: EXPECTED_FAIL стал \
	  # списком из нескольких проб, и "06_error_paths" != "06 13". \
	  # Пробелы по краям превращают список в единственное слово, \
	  # внутри которого поиск ведётся как по отдельным именам. \
	  case " $(EXPECTED_FAIL) " in \
	    *" $$p "*) expected=1 ;; \
	    *) expected=0 ;; \
	  esac; \
	  if [ $$expected -eq 1 ]; then \
	    if [ $$code -ne 0 ]; then \
	      echo "ожидаемый сбой (код $$code) — не завершается в QEMU"; \
	    else \
	      echo "НЕОЖИДАННО ПРОШЛА: обработала BKPT и завершилась штатно"; rc=$$((rc+1)); \
	    fi; \
	  elif [ $$code -eq 0 ]; then \
	    echo "OK"; \
	  else \
	    echo "НЕ СОВПАЛО (код $$code)"; rc=$$((rc+1)); \
	  fi; \
	done; \
	echo ""; \
	if [ $$rc -eq 0 ]; then \
	  echo "все пробы ведут себя ожидаемо"; \
	else \
	  echo "неожиданных результатов: $$rc"; \
	fi; \
	exit $$rc

clean:
	rm -rf build

help:
	@echo "PROBE=$(PROBE) ($(PROBE_FILE)), профиль $(PROFILE)"
	@echo ""
	@echo "  make clab               сборка .bin для ITMO.cLab"
	@echo "  make qemu|flash         сборка для других профилей"
	@echo "  make run                прогон в QEMU и разбор буферов CCM"
	@echo "  make inspect            статический разбор .bin без запуска"
	@echo "  make all-probes         собрать все пробы"
	@echo "  make run-all           прогнать все пробы в QEMU"
	@echo "  make size               размеры секций"
	@echo "  make check              проверка DWARF (требование R22)"
	@echo ""
	@echo "Пробы: $(PROBE_NAMES)"
	@echo "Флажки: EXTRA='-DSTOP_VARIANT=3' | '-DFAULT_STOP=1' | '-DFILL_N=2500'"

-include $(DEPS)