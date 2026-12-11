/* RTDV v1, single-core STM32F4 (reset HSI 16 MHz). All writers run
 * under PRIMASK; the NMI/fault path can invalidate, but never writes an event. */
#include <stdint.h>
#include <stddef.h>
#include "task_names.h"

typedef uint32_t u32;
typedef uint64_t u64;
typedef uint16_t u16;
#ifndef RTDV_EVENT_CAPACITY
#define RTDV_EVENT_CAPACITY 256
#endif
enum { TASKS = 8, SLOTS = RTDV_EVENT_CAPACITY, STACK_BYTES = 2048 };
_Static_assert(SLOTS >= 2 && !(SLOTS & (SLOTS-1)), "ring capacity");
#ifndef RTDV_SNAPSHOT_HZ
#define RTDV_SNAPSHOT_HZ 10
#endif
_Static_assert(RTDV_SNAPSHOT_HZ > 0 && RTDV_SNAPSHOT_HZ <= 1000, "snapshot frequency");
struct Control {
    u32 guard, life; u64 boot;
    u32 flags, reserved[3], head, has_events, heartbeat, faults, skips, tail[3];
};
struct Task {
    u32 id; u16 state, wait, base, priority;
    u32 flags, object, stack, bytes, peak;
    u64 time, switches, since, deadline;
    char name[24]; u32 result, reserved;
};
struct Header {
    u32 guard, used; u64 boot, number, ticks, watermark;
    u32 current, count, flags, reserved[3];
};
struct Snapshot { struct Header h; struct Task task[TASKS]; };
struct Event { u32 guard; u16 type, flags; u64 seq, ticks; u32 a,b,c,reserved; };
struct Area { struct Control ctl; struct Snapshot snap; struct Event ring[SLOTS]; };
struct Descriptor {
    u32 magic; u16 major,minor; u32 size, features, endian, addr_bytes;
    u32 ram, bytes, ctl, ctl_bytes, snap, snap_bytes, header, task, tasks;
    u32 events, stride, capacity, hz, clocks; unsigned char build[16];
};
_Static_assert(sizeof(struct Control)==64 && offsetof(struct Control,head)==32, "control ABI");
_Static_assert(sizeof(struct Task)==96 && offsetof(struct Task,time)==32 && offsetof(struct Task,name)==64, "task ABI");
_Static_assert(sizeof(struct Header)==64 && offsetof(struct Header,current)==40, "snapshot ABI");
_Static_assert(sizeof(struct Event)==40 && offsetof(struct Event,seq)==8 && offsetof(struct Event,a)==24, "event ABI");
_Static_assert(sizeof(struct Descriptor)==96 && offsetof(struct Descriptor,build)==80, "descriptor ABI");
static volatile struct Area area __attribute__((section(".rtos_live"),aligned(8)));
#define ADDRESS(x) ((u32)(uintptr_t)&(x))
__attribute__((used,retain,aligned(8))) const struct Descriptor rtos_debug_info = {
    0x56445452,1,0,96,7,0x01020304,4, ADDRESS(area),sizeof area,
    ADDRESS(area.ctl),64, ADDRESS(area.snap),sizeof area.snap,64,96,TASKS,
    ADDRESS(area.ring),40,SLOTS,1000000,3,{RTDV_BUILD_ID}
};
#define TASK_NAME(name,id) [id-1] = #name,
static const char names[TASKS][24] = { SELFTEST_TASKS(TASK_NAME) };
extern u32 rtos_arena[];
static struct Snapshot working, model;
static u64 ticks, assigned_at, seq, published;
static u32 last_counter, last_publish, scanning;
/* Maximum observed DWT cycles, inspectable in the ELF without extending the wire ABI. */
static volatile u32 capture_cycles_max, publish_cycles_max, switch_hook_cycles_max;
#define REG(addr) (*(volatile u32 *)(uintptr_t)(addr))
#define COUNTER REG(0x40000c24)
#define CYCLES REG(0xe0001004)
static void observed(volatile u32 *high, u32 start) {
    u32 elapsed=CYCLES-start;
    if (elapsed>*high) *high=elapsed;
}
static inline void barrier(void) { __asm volatile("dsb" ::: "memory"); }
static inline u32 lock(void) {
    u32 mask;
    __asm volatile("mrs %0, primask\n cpsid i" : "=r"(mask) :: "memory");
    return mask;
}
static inline void unlock(u32 mask) { __asm volatile("msr primask,%0" :: "r"(mask) : "memory"); }
static u64 now(void) {
    u32 sample=COUNTER;
    ticks+=(u32)(sample-last_counter);
    last_counter=sample;
    return ticks;
}
void rtos_live_early(void) {
    area.ctl.guard |= 1;
    barrier();
    area.ctl.life=0;
    area.ctl.boot++;
    if (!area.ctl.boot) area.ctl.boot=1;
}
void rtos_live_fault(void) {
    area.ctl.guard |= 1;
    barrier();
    area.ctl.life=2;
    area.ctl.flags=0;
    barrier();
    area.ctl.guard++;
}
void rtos_live_init(void) {
    /* TIM5 counts through WFI; DBGMCU freezes it at a debug halt. */
    REG(0x40023840) |= 1u<<3;
    (void)REG(0x40023840);
    REG(0x40023860) |= 1u<<3;
    REG(0xe0042004) |= 1u; /* DBG_SLEEP: keep the debug port accessible in Idle/WFI. */
    REG(0xe0042008) |= 1u<<3;
    REG(0x40000c00)=0; REG(0x40000c08)=0; REG(0x40000c0c)=0;
    REG(0x40000c28)=15; REG(0x40000c2c)=UINT32_MAX;
    REG(0x40000c14)=1; REG(0x40000c10)=0; COUNTER=0; REG(0x40000c00)=1;
    for (size_t i=16;i<sizeof area;i++) ((volatile unsigned char *)&area)[i]=0;
    area.ctl.flags=3; area.ctl.life=1;
    barrier(); area.ctl.guard++;
}
static void event(u64 t,u16 type,u32 a,u32 b,u32 c) {
    if (seq==UINT64_MAX) { area.ctl.faults=UINT32_MAX; rtos_live_fault(); return; }
    volatile struct Event *e=&area.ring[seq & (SLOTS-1)];
    ++seq;
    e->guard++; barrier();
    e->type=type; e->flags=0; e->seq=seq; e->ticks=t;
    e->a=a; e->b=b; e->c=c; e->reserved=0;
    barrier(); e->guard++; barrier();
    area.ctl.head=(u32)seq;
    if (!area.ctl.has_events) { barrier(); area.ctl.has_events=1; }
}
static void account(u64 t) {
    if (model.h.current) model.task[model.h.current-1].time+=t-assigned_at;
    assigned_at=t;
}
void rtos_live_switch(u32 next,u32 old) {
    if (next==old || area.ctl.life!=1) return;
    u32 mask=lock(), start=CYCLES; u64 t=now();
    account(t); model.h.current=next; model.task[next-1].switches++;
    event(t,1,old,next,0);
    observed(&switch_hook_cycles_max,start);
    unlock(mask);
}
void live_hook(u32 kind,u32 id,u32 arg,u32 detail) __asm__("luch___module$6_kernel$live_hook");
void live_hook(u32 kind,u32 id,u32 arg,u32 detail) {
    if (!id || id>TASKS || area.ctl.life!=1) return;
    u32 mask=lock(); u64 t=now();
    struct Task *task=&model.task[id-1];
    if (kind==1) {
        task->id=id; task->state=1; task->base=task->priority=arg;
        task->flags=8|(id==Idle ? 32:0);
        task->stack=ADDRESS(rtos_arena[(id-1)*STACK_BYTES/4]); task->bytes=STACK_BYTES;
        for (size_t i=0;i<sizeof task->name;i++) task->name[i]=names[id-1][i];
        model.h.count=id;
        event(t,2,id,1,0);
    } else if (kind>=33 && kind<=39) {
        u32 wait=kind-32;
        if (wait==4) wait=5; else if (wait==5) wait=4; /* kernel SEND/RECEIVE */
        task->state=2; task->wait=wait; task->object=arg;
        task->since=t; task->flags|=2;
        if (detail) { task->deadline=t+(u64)detail*1000; task->flags|=4; }
        event(t,2,id,2|(wait<<16),arg);
    } else if (kind==6) {
        task->result=arg==0 ? 1 : arg==1 ? 2 : 4;
        event(t,4,id,task->result,detail);
        task->state=1; task->wait=0; task->object=0; task->flags&=~6u;
        task->since=task->deadline=0;
        event(t,2,id,1,0);
    } else if (kind==7) {
        u32 old=task->priority; task->priority=arg;
        event(t,3,id,old|(arg<<16),task->base);
    }
    unlock(mask);
}
void rtos_live_tick(void) {
    if (area.ctl.life!=1) return;
    u32 mask=lock(), start=CYCLES;
    /* This profile supports reset HSI with undivided AHB/APB1 and ordinary WFI. */
    if ((area.ctl.flags&1) && ((REG(0x40023808)&0x1cfc) || (REG(0xe000ed10)&4))) {
        area.ctl.guard++; barrier();
        area.ctl.flags=0; barrier(); area.ctl.guard++;
    }
    u64 t=now(); /* extend the counter even with no events */
    if (published && (u32)t-last_publish < 1000000/RTDV_SNAPSHOT_HZ) { unlock(mask); return; }
    if (published==UINT64_MAX) { rtos_live_fault(); unlock(mask); return; }
    last_publish=(u32)t;
    account(t);
    model.h.used=64+model.h.count*96; model.h.boot=area.ctl.boot;
    model.h.number=++published; model.h.ticks=t; model.h.watermark=seq;
    model.h.flags=1|((area.ctl.flags&1)<<1);
    for (size_t i=0;i<model.h.used/4;i++)
        ((volatile u32 *)&working)[i]=((const u32 *)&model)[i];
    observed(&capture_cycles_max,start);
    unlock(mask);
    start=CYCLES;
    /* Single SysTick publisher. Paint scan outside PRIMASK, one stack per sample. */
    if (working.h.count) {
        u32 index=scanning++%working.h.count;
        struct Task *task=&working.task[index];
        u32 used=task->bytes;
        const volatile u32 *p=(const volatile u32 *)(uintptr_t)task->stack;
        while (used && *p++==0xa5a5a5a5) used-=4;
        mask=lock();
        if (used>model.task[index].peak) model.task[index].peak=used;
        model.task[index].flags|=1;
        unlock(mask);
        /* This observation belongs to the next capture. */
    }
    area.snap.h.guard++; barrier();
    for (size_t i=4;i<working.h.used;i+=4)
        ((volatile u32 *)&area.snap)[i/4]=((const u32 *)&working)[i/4];
    barrier(); area.snap.h.guard++; barrier(); area.ctl.heartbeat++;
    observed(&publish_cycles_max,start);
}
