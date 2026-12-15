/* Native entry points for the terminal and register fixture. All scheduler
 * and object operations are in selftest.luch, linked against the normal OS. */
#include <stdint.h>
#include "task_names.h"

typedef uint32_t word;
extern word luch_timers(void), luch_fifo(void), luch_preempted(void), luch_idle_check(void);
extern word luch_wait_once(void), luch_mutexes(void), luch_irq_queue(void), luch_requests(void);
extern word luch_critical_check(void), luch_diagnostics(void), luch_timing(void);
extern word luch_owner_gate_wait(void), luch_start_owner(void), luch_await_ack(void);
extern word luch_sleep_ms(word), luch_command(void), luch_challenge(word), luch_metric(word);
extern word luch_helper_error(void);
extern void luch_begin_command(void);
enum State { TICK, LOW_PRIORITY, DONOR_PRIORITY, MUTEX_STAGE, PEER_MODE, TIMER_DROPS,
    GENERATION, ACCEPT_PRIORITY, TIMER_ON, IDLE_SAMPLES, IRQ_VECTOR, IRQ_WAITER,
    IRQ_DELTA, REQUEST_STATUS, OWNER_BASE, WORKER_BASE, MASK_PERIODS, IRQ_START };
extern void luch_owner_task(word), luch_peer_task(void), luch_donor_task(void);
extern void luch_worker_task(void), luch_telemetry_task(void);
extern void luch_medium_task(void);
extern word luch_manual_mutex(word), luch_manual_peer(word), luch_trace_len(void), luch_trace_field(word);
extern word luch_manual_put(word), luch_manual_get(void), luch_manual_timer(void), luch_state(word);
extern word luch_manual_irq(void), luch_masked_ticks(void);
extern word probe_registers(word, volatile word *, volatile word *);

static volatile word owner_started, release_owner;
static word context(void) {
    if (luch_start_owner() || luch_sleep_ms(5) || !owner_started) return 102;
    if (!probe_registers(0x2200, &release_owner, &owner_started) || luch_await_ack()) return 103;
    return 0;
}

static const struct { const char *name; word (*run)(void); } checks[] = {
    {"08 TIME / TIMER WRAP, FULL, CATCH-UP", luch_timers},
    {"03 READY FIFO / YIELD", luch_fifo},
    {"01 PSP / INTEGER + FPU CONTEXT", context},
    {"02 PRIORITY PREEMPTION", luch_preempted},
    {"04 BLOCKING / IDLE", luch_idle_check},
    {"05 SEMAPHORE / SIGNAL VS TIMEOUT", luch_wait_once},
    {"06 MUTEX / PRIORITY INHERITANCE", luch_mutexes},
    {"07 ISR / FIFO QUEUE", luch_irq_queue},
    {"09 REQUEST / BUSY / LATE REPLY", luch_requests},
    {"10 NESTED CRITICAL SECTION", luch_critical_check},
    {"11 DIAGNOSTICS / STACKS", luch_diagnostics},
    {"12 CYCLE MEASUREMENTS", luch_timing},
};
enum { COUNT = sizeof checks / sizeof checks[0] };
_Static_assert(COUNT == 12, "one check per acceptance criterion");
static word passed, failure;
static volatile word tx_failure;

static void put(char c) {
    if (tx_failure) return;
    for (word retry = 0; (*(volatile word *)0x40011400 & 0x80) == 0; ++retry) {
        if (retry == 1000000) { tx_failure = 1307; return; }
    }
    *(volatile word *)0x40011404 = (unsigned char)c;
}
static void text(const char *s) { while (*s) put(*s++); }
static void number(word n) {
    char digits[10];
    unsigned len = 0;
    do { digits[len++] = '0' + n % 10; n /= 10; } while (n);
    while (len) put(digits[--len]);
}
static void result(unsigned i) {
    text(i < passed ? "PASS " : "FAIL ");
    text(checks[i].name);
    if (i == passed) { text(" site="); number(failure); }
    text("\r\n");
}
static void report(void) {
    static const char *const labels[] = {"samples","telemetry","switches","switch_max_cycles",
        "critical_max_cycles","wake_max_cycles","stack_peak_bytes","idle_ticks","irq_drops","missed_periods"};
    text("SDK1 RTOS SELFTEST v1\r\n");
    for (unsigned i = 0; i < passed; ++i) result(i);
    if (failure) result(passed);
    for (unsigned i = 0; i < sizeof labels / sizeof labels[0]; ++i) {
        text(labels[i]); put('='); number(luch_metric(i)); text("\r\n");
    }
    text("TOTAL "); number(passed); text("/12 "); text(failure ? "FAIL\r\n" : "PASS\r\n");
}
static void field(const char *label, word value) { text(label); number(value); }
static void help(void) {
    text("SDK1 RTOS LAB. Try M U, then M H U; compare dispatch order.\r\n"
         "M lock(low) H contend(high) U release low+medium together\r\n"
         "F yield peers | S wait semaphore | G give | I wake from SysTick\r\n"
         "+X enqueue X | - dequeue | T periodic enqueue on/off | D state\r\n"
         "C mask for five ticks | !X worker request | V boot checks | ? help\r\n");
}
static void status(word rc) {
    static const char *const names[] = {"OK","TIMEOUT","WOULD_BLOCK","INVALID","CONTEXT","FULL","BUSY"};
    text(rc < sizeof names / sizeof names[0] ? names[rc] : "ERROR"); text("\r\n");
}
static void history(void) {
    static const char *const names[] = {"?","LOCKED","WAIT_LOCK","LOW_RUN","ACQUIRED",
        "RELEASED","MEDIUM_RUN","RUN","WAIT_SEM","GOT_PERMIT"};
    for (word i = 0; i < luch_trace_len(); ++i) {
        word n = 4*i, event = luch_trace_field(n);
        field("t=",luch_trace_field(n+3)); field(" task=",luch_trace_field(n+1));
        field(" prio=",luch_trace_field(n+2)); put(' ');
        text(event < sizeof names / sizeof names[0] ? names[event] : "?"); text("\r\n");
    }
}
static void interact(word cmd) {
    word rc;
    luch_begin_command();
    switch (cmd) {
    case 'M': case 'H': case 'U':
        rc = luch_manual_mutex(cmd); status(rc); history();
        field("LOW base=",luch_state(OWNER_BASE)); field(" effective=",luch_state(LOW_PRIORITY)); text("\r\n"); break;
    case 'F': case 'S': case 'G':
        status(luch_manual_peer(cmd)); history(); break;
    case 'I':
        rc = luch_manual_irq(); status(rc);
        if (rc) break;
        field("IRQ vector=",luch_state(IRQ_VECTOR)); field(" woke task=",luch_state(IRQ_WAITER));
        field(" start=",luch_state(IRQ_START)); field(" delta=",luch_state(IRQ_DELTA)); text("\r\n");
        break;
    case 'C':
        field("COUNTFLAG wraps=",luch_state(MASK_PERIODS)); field(" elapsed ticks=",luch_masked_ticks()); text("\r\n"); break;
    case '+':
        status(luch_manual_put(luch_command())); break;
    case '-':
        rc = luch_manual_get();
        if (rc == UINT32_MAX) text("EMPTY"); else field("FIFO value=",rc);
        text("\r\n"); break;
    case 'T':
        text(luch_manual_timer() ? "TIMER ON period=1000 ms\r\n" : "TIMER OFF\r\n"); break;
    case 'D':
        field("tick=",luch_state(TICK)); field(" idle_samples=",luch_state(IDLE_SAMPLES));
        field(" low_priority=",luch_state(LOW_PRIORITY)); field(" timer_on=",luch_state(TIMER_ON));
        field(" timer_drops=",luch_state(TIMER_DROPS)); text("\r\n"); break;
    case '!': {
        word value = luch_command(), reply = luch_challenge(value);
        if (reply == UINT32_MAX) { status(luch_state(REQUEST_STATUS)); break; }
        field("RX=",value); field(" WORKER=",reply); field(" generation=",luch_state(GENERATION));
        field(" worker_base=",luch_state(WORKER_BASE)); field(" effective_at_accept=",luch_state(ACCEPT_PRIORITY)); text("\r\n"); break;
    }
    default: help();
    }
    if (luch_helper_error()) { field("FAIL site=",luch_helper_error()); text("\r\n"); }
}
static void console(void) {
    while (passed < COUNT) {
        text("RUN "); text(checks[passed].name); text("\r\n");
        failure = checks[passed].run();
        if (!failure) failure = luch_helper_error();
        if (failure) break;
        ++passed;
    }
    if (failure) report();
    help(); text("> ");
    for (;;) {
        word cmd = luch_command();
        if (cmd == '\r' || cmd == '\n' || cmd == ' ') continue;
        if (cmd == 'V') report();
        else if (cmd == '?') help();
        else if (failure) result(passed);
        else interact(cmd);
        text("> ");
    }
}
void luch_rtos_entry(enum LuchRtosTaskName task) {
    switch (task) {
    case Idle: break; /* The port dispatches Idle directly in assembly. */
    case Console: console(); break;
    case Peer: luch_peer_task(); break;
    case Donor: luch_donor_task(); break;
    case Owner:
        if (!luch_owner_gate_wait())
            luch_owner_task(probe_registers(0x5500, &owner_started, &release_owner));
        break;
    case Worker: luch_worker_task(); break;
    case Telemetry: luch_telemetry_task(); break;
    case Medium: luch_medium_task(); break;
    }
}
