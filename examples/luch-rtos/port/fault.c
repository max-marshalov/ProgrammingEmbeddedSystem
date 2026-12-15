/* Terminal Cortex-M4F fault snapshot. The handler runs with a dedicated MSP. */
#include <stdint.h>

enum exception { HardFault = 3, MemManage, BusFault, UsageFault };

volatile struct {
    uint32_t magic, version;
    enum exception exception;
    uint32_t task_id, cfsr, hfsr, mmfar, bfar;
    uint32_t exc_return, msp, psp;
    uint32_t frame_valid, pc, lr, xpsr;
} rtos_fault;

extern const uint32_t rtos_id;
extern char rtos_arena[], rtos_arena_end[], _ebss[], _estack[];
extern volatile uint32_t luch_program_state, luch_fault_status;

#define SCB_WORD(addr) (*(volatile const uint32_t *)(addr))

static void capture_frame(uint32_t ret, uintptr_t msp, uintptr_t psp,
                          uint32_t task, uint32_t cfsr) {
    /* A stacking, unstacking or lazy FP save fault can leave a partial frame. */
    if (cfsr & 0x3838u) return;
    switch (ret | 0x10u) { /* bit 4 selects basic vs extended frame */
    case 0xfffffff1u: case 0xfffffff9u: case 0xfffffffdu: break;
    default: return;
    }

    uintptr_t low = (uintptr_t)_ebss, high = (uintptr_t)_estack, sp = msp;
    if (ret & 4u) {
        const unsigned stack_size = 2048;
        if (task == 0 || task > ((uintptr_t)rtos_arena_end - (uintptr_t)rtos_arena) / stack_size) return;
        high = (uintptr_t)rtos_arena + task * stack_size;
        low = high - stack_size;
        sp = psp;
    }
    unsigned size = (ret & 0x10u) ? 32 : 104;
    if ((sp & 3u) || sp < low || sp > high - size) return;
    volatile const uint32_t *frame = (volatile const uint32_t *)sp;
    uint32_t xpsr = frame[7];
    if ((xpsr & (1u << 9)) && high - sp < size + 4) return;
    rtos_fault.pc = frame[6];
    rtos_fault.lr = frame[5];
    rtos_fault.xpsr = xpsr;
    rtos_fault.frame_valid = 1;
}

void rtos_record_fault(uint32_t ret, uintptr_t msp, uintptr_t psp, enum exception exception) {
#ifdef RTOS_LIVE
    extern void rtos_live_fault(void);
    rtos_live_fault();
#endif
    uint32_t cfsr = SCB_WORD(0xe000ed28u), hfsr = SCB_WORD(0xe000ed2cu);
    uint32_t task = rtos_id;
    rtos_fault.magic = 0;
    rtos_fault.version = 1;
    rtos_fault.exception = exception;
    rtos_fault.task_id = task;
    rtos_fault.cfsr = cfsr;
    rtos_fault.hfsr = hfsr;
    rtos_fault.mmfar = (cfsr & (1u << 7)) ? SCB_WORD(0xe000ed34u) : 0;
    rtos_fault.bfar = (cfsr & (1u << 15)) ? SCB_WORD(0xe000ed38u) : 0;
    rtos_fault.exc_return = ret;
    rtos_fault.msp = msp;
    rtos_fault.psp = psp;
    rtos_fault.frame_valid = 0;
    rtos_fault.pc = rtos_fault.lr = rtos_fault.xpsr = 0;
    capture_frame(ret, msp, psp, task, cfsr);
    luch_fault_status = hfsr;
    luch_program_state = 4;
    __asm volatile ("dmb" ::: "memory");
    rtos_fault.magic = 0x4c464c54u;
}
