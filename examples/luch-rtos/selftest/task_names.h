/* Static task IDs used by each debug image and its HALT/live metadata. */
#ifdef RTOS_F407
#define SELFTEST_TASKS(X) X(Idle,1) X(Sampler,2) X(Worker,3) X(SignalRx,4) \
    X(SignalTx,5) X(TimeoutProbe,6) X(Background,7) X(FaultControl,8)
#else
#define SELFTEST_TASKS(X) \
    X(Idle,1) X(Console,2) X(Peer,3) X(Donor,4) X(Owner,5) \
    X(Worker,6) X(Telemetry,7) X(Medium,8)
#endif
#define TASK_ID(name,id) name = id,
enum LuchRtosTaskName { SELFTEST_TASKS(TASK_ID) };
#undef TASK_ID
