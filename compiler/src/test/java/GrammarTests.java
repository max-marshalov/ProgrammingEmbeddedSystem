import org.antlr.v4.runtime.*;
import luch.grammar.LuchBaseLexer;
import luch.grammar.LuchBaseParser;
import java.util.List;

public final class GrammarTests {
    private static final class Errors extends BaseErrorListener {
        int count;
        @Override public void syntaxError(Recognizer<?, ?> r, Object token, int line, int column,
                                          String message, RecognitionException exception) { count++; }
    }

    private static LuchBaseParser parser(String source, Errors errors) {
        LuchBaseLexer lexer = new LuchBaseLexer(CharStreams.fromString(source));
        lexer.removeErrorListeners();
        lexer.addErrorListener(errors);
        LuchBaseParser parser = new LuchBaseParser(new CommonTokenStream(lexer));
        parser.removeErrorListeners();
        parser.addErrorListener(errors);
        return parser;
    }

    private static void accepts(String source) {
        Errors errors = new Errors();
        parser(source, errors).program();
        if (errors.count != 0) throw new AssertionError("Unexpected rejection: " + source);
    }

    private static void rejects(String source) {
        Errors errors = new Errors();
        parser(source, errors).program();
        if (errors.count == 0) throw new AssertionError("Unexpected acceptance: " + source);
    }

    public static void main(String[] args) {
        accepts("fn main() { let n: i32 = 0; while n < 10 { n = n + 1; } }");
        accepts("fn f(x: u8, y: u8) -> bool { if (x < y) { return true; } else if x == y { return false; } else { return f(y, x); } }");
        accepts("fn main() -> void { let x: u32 = 0xDEAD_BEEF +| 0b10u32; { x = x -| 1; }; while true { continue; break; }; return; }");
        accepts("// one\r\nfn f() { /* two */ let x: i8 = -128i8; let b: bool = !(x as i32 == 0); }");
        accepts("fn f() { let x: u8 = @read_volatile_u8(0); @write_volatile_u8(0, x); @dmb(); }");
        accepts("fn f() { @unknown(); }");
        rejects("fn f() {}; ");
        rejects("fn f(x: void) {}");
        rejects("fn f() { let x: i32 = 1 }");
        rejects("fn f() { let str: i32 = 1; }");
        rejects("fn f() { let x: i32 = 1_u8; }");
        rejects("fn f() { let x: i32 = 0x_FF; }");
        rejects("fn f() { a = b = 1; }");
        rejects("fn f() {} trailing");
        rejects("fn f() { let x: i32 = \"unsupported\"; }");
        rejects("fn f() { /* unterminated");
        rejects("fn f() { @read_volatile_u8; }");
        rejects("fn f() { @ read_volatile_u8(0); }");
        rejects("fn f() { @read_volatile_u8(0; }");

        Errors errors = new Errors();
        LuchBaseParser p = parser("fn f() { let x: i32 = 1 + 2 * 3 << 1; }", errors);
        LuchBaseParser.ProgramContext program = p.program();
        LuchBaseParser.AdditiveContext sum = program.functionDecl(0).block().statement(0)
            .expression().logicalOr().logicalAnd(0).comparison(0).additive(0);
        if (errors.count != 0 || sum.multiplicative().size() != 2 ||
            sum.multiplicative(1).castExpr().size() != 3) throw new AssertionError("Incorrect precedence");

        LuchBaseLexer lexer = new LuchBaseLexer(CharStreams.fromString("a+|b a-|b a|b"));
        List<? extends Token> tokens = lexer.getAllTokens();
        if (tokens.get(1).getType() != LuchBaseLexer.SAT_ADD ||
            tokens.get(4).getType() != LuchBaseLexer.SAT_SUB ||
            tokens.get(7).getType() != LuchBaseLexer.BIT_OR) throw new AssertionError("Incorrect maximal munch");
        System.out.println("Grammar: all checks passed");
    }
}
