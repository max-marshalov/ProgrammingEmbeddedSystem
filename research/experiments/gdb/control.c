/* Toolchain control sample only; this is not a Luch compiler fixture. */
volatile int RESULT;
_Bool FLAG;

__attribute__((noinline)) int increment(int x) {
    int bumped = x + 1;
    return bumped;
}

__attribute__((noinline)) int worker(int x) {
    int bumped = increment(x);
    int total = bumped + 5;
    return total;
}

void entry(void) {
    int input = 10;
    int output = worker(input);
    RESULT = output;
    FLAG = output == 16;
}
