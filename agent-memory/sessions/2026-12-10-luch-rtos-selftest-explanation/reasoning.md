# Reasoning

- Use current source code as the strongest evidence; local documentation and prior hardware session corroborate it.
- Explain the startup/link wrapping because it connects C reset code, the assembly port, Luch `main`, and the C task dispatcher.
- Describe the manual `M H U` sequence because it makes scheduler and Viewer behavior concrete.
- Note that semaphores, queues, and timers are tested but are not resources displayed by the current Viewer.
- Current selftest sources do not call `diag.context`; stack/context fields therefore remain unpublished even though the ABI and UI support them.
