#define _POSIX_C_SOURCE 200809L
#include <errno.h>
#include <fcntl.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/mman.h>
#include <sys/stat.h>
#include <time.h>
#include <unistd.h>

#define ASSET_ADDR 0x08040000u
#define CCM_ADDR   0x10000000u
#define CCM_SIZE   0x10000u
extern uint32_t luch_run(void);
void __luch_runtime_error(int code) { fprintf(stderr, "luch runtime error %d\n", code); exit(100 + code); }
static void die(const char *s) { perror(s); exit(2); }

int main(int argc, char **argv) {
    unsigned long parsed = 100;
    if (argc > 2) {
        char *end = NULL;
        errno = 0;
        parsed = strtoul(argv[2], &end, 10);
        if (errno != 0 || end == argv[2] || *end != '\0' || parsed == 0 || parsed > 1000000UL) {
            fprintf(stderr, "frames must be 1..1000000\n");
            return 2;
        }
    }
    int frames = (int)parsed;
    if (argc < 2) { fprintf(stderr, "usage: %s assets.bin [frames]\n", argv[0]); return 2; }
    int fd = open(argv[1], O_RDONLY); if (fd < 0) die("open");
    struct stat st; if (fstat(fd, &st) != 0 || st.st_size <= 0) die("stat");
    if (mmap((void *)(uintptr_t)ASSET_ADDR, (size_t)st.st_size, PROT_READ, MAP_PRIVATE | MAP_FIXED, fd, 0) == MAP_FAILED) die("mmap assets");
    void *ccm = mmap((void *)(uintptr_t)CCM_ADDR, CCM_SIZE, PROT_READ | PROT_WRITE, MAP_PRIVATE | MAP_ANONYMOUS | MAP_FIXED, -1, 0);
    if (ccm == MAP_FAILED) die("mmap ccm");
    memset(ccm, 0, CCM_SIZE);
    struct timespec a, b;
    clock_gettime(CLOCK_MONOTONIC, &a);
    for (int i = 0; i < frames; i++) {
        if (luch_run() != 0) { fprintf(stderr, "frame failed at %d\n", i); return 1; }
    }
    clock_gettime(CLOCK_MONOTONIC, &b);
    double ms = (b.tv_sec - a.tv_sec) * 1e3 + (b.tv_nsec - a.tv_nsec) / 1e6;
    printf("host frames=%d total=%.3f ms per_frame=%.3f ms\n", frames, ms, ms / frames);
    return 0;
}
