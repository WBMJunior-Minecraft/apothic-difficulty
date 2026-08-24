package io.github.wbmjunior.apothicdifficulty.expr;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A tiny, dependency-free arithmetic expression evaluator.
 *
 * <p>Supports {@code + - * / % ^}, parentheses, comparison operators
 * ({@code < <= > >= == !=}), variables, and a function library. Expressions are
 * parsed once into an AST and can then be evaluated repeatedly against different
 * variable maps, which keeps per-mob evaluation cheap.
 *
 * <p>Unknown variables resolve to {@code 0} rather than throwing, so a config that
 * references an attribute from a mod that is not installed still evaluates.
 */
public final class Expr {

    public interface Node {
        double eval(Map<String, Double> vars);
    }

    private final Node root;
    private final String source;

    private Expr(Node root, String source) {
        this.root = root;
        this.source = source;
    }

    public static Expr parse(String input) throws ExprException {
        List<Token> tokens = new Lexer(input).lex();
        Parser parser = new Parser(tokens, input);
        Node node = parser.parseExpression(0);
        parser.expectEnd();
        return new Expr(node, input);
    }

    public double eval(Map<String, Double> vars) {
        double v = root.eval(vars);
        return Double.isFinite(v) ? v : 0.0;
    }

    public String source() {
        return source;
    }

    public static final class ExprException extends Exception {
        public ExprException(String message) {
            super(message);
        }
    }

    // ---------------- lexer ----------------

    private enum Kind { NUMBER, IDENT, OP, LPAREN, RPAREN, COMMA, END }

    private record Token(Kind kind, String text, double number, int pos) {}

    private static final class Lexer {
        private final String src;
        private int i = 0;

        Lexer(String src) {
            this.src = src;
        }

        List<Token> lex() throws ExprException {
            List<Token> out = new ArrayList<>();
            while (i < src.length()) {
                char c = src.charAt(i);
                if (Character.isWhitespace(c)) {
                    i++;
                } else if (Character.isDigit(c) || (c == '.' && i + 1 < src.length() && Character.isDigit(src.charAt(i + 1)))) {
                    int start = i;
                    while (i < src.length() && (Character.isDigit(src.charAt(i)) || src.charAt(i) == '.')) i++;
                    if (i < src.length() && (src.charAt(i) == 'e' || src.charAt(i) == 'E')) {
                        int save = i;
                        i++;
                        if (i < src.length() && (src.charAt(i) == '+' || src.charAt(i) == '-')) i++;
                        if (i < src.length() && Character.isDigit(src.charAt(i))) {
                            while (i < src.length() && Character.isDigit(src.charAt(i))) i++;
                        } else {
                            i = save;
                        }
                    }
                    String text = src.substring(start, i);
                    try {
                        out.add(new Token(Kind.NUMBER, text, Double.parseDouble(text), start));
                    } catch (NumberFormatException e) {
                        throw new ExprException("bad number '" + text + "' at " + start);
                    }
                } else if (Character.isLetter(c) || c == '_') {
                    int start = i;
                    while (i < src.length() && (Character.isLetterOrDigit(src.charAt(i)) || src.charAt(i) == '_' || src.charAt(i) == '.' || src.charAt(i) == ':')) i++;
                    out.add(new Token(Kind.IDENT, src.substring(start, i), 0, start));
                } else if (c == '(') {
                    out.add(new Token(Kind.LPAREN, "(", 0, i++));
                } else if (c == ')') {
                    out.add(new Token(Kind.RPAREN, ")", 0, i++));
                } else if (c == ',') {
                    out.add(new Token(Kind.COMMA, ",", 0, i++));
                } else {
                    String two = i + 1 < src.length() ? src.substring(i, i + 2) : "";
                    if (two.equals("<=") || two.equals(">=") || two.equals("==") || two.equals("!=") || two.equals("&&") || two.equals("||")) {
                        out.add(new Token(Kind.OP, two, 0, i));
                        i += 2;
                    } else if ("+-*/%^<>".indexOf(c) >= 0) {
                        out.add(new Token(Kind.OP, String.valueOf(c), 0, i++));
                    } else {
                        throw new ExprException("unexpected character '" + c + "' at " + i);
                    }
                }
            }
            out.add(new Token(Kind.END, "", 0, src.length()));
            return out;
        }
    }

    // ---------------- parser ----------------

    private static int precedence(String op) {
        return switch (op) {
            case "||" -> 1;
            case "&&" -> 2;
            case "==", "!=", "<", "<=", ">", ">=" -> 3;
            case "+", "-" -> 4;
            case "*", "/", "%" -> 5;
            case "^" -> 6;
            default -> -1;
        };
    }

    private static boolean rightAssociative(String op) {
        return op.equals("^");
    }

    private static final class Parser {
        private final List<Token> tokens;
        private final String src;
        private int pos = 0;

        Parser(List<Token> tokens, String src) {
            this.tokens = tokens;
            this.src = src;
        }

        private Token peek() {
            return tokens.get(pos);
        }

        private Token next() {
            return tokens.get(pos++);
        }

        void expectEnd() throws ExprException {
            if (peek().kind() != Kind.END) {
                throw new ExprException("unexpected '" + peek().text() + "' at " + peek().pos() + " in: " + src);
            }
        }

        Node parseExpression(int minPrec) throws ExprException {
            Node left = parseUnary();
            while (peek().kind() == Kind.OP) {
                String op = peek().text();
                int prec = precedence(op);
                if (prec < 0 || prec < minPrec) break;
                next();
                Node right = parseExpression(rightAssociative(op) ? prec : prec + 1);
                left = binary(op, left, right);
            }
            return left;
        }

        private Node parseUnary() throws ExprException {
            Token t = peek();
            if (t.kind() == Kind.OP && (t.text().equals("-") || t.text().equals("+"))) {
                next();
                Node operand = parseUnary();
                return t.text().equals("-") ? vars -> -operand.eval(vars) : operand;
            }
            return parsePrimary();
        }

        private Node parsePrimary() throws ExprException {
            Token t = next();
            switch (t.kind()) {
                case NUMBER -> {
                    double v = t.number();
                    return vars -> v;
                }
                case LPAREN -> {
                    Node inner = parseExpression(0);
                    if (next().kind() != Kind.RPAREN) throw new ExprException("expected ')' in: " + src);
                    return inner;
                }
                case IDENT -> {
                    String name = t.text();
                    if (peek().kind() == Kind.LPAREN) {
                        next();
                        List<Node> args = new ArrayList<>();
                        if (peek().kind() != Kind.RPAREN) {
                            args.add(parseExpression(0));
                            while (peek().kind() == Kind.COMMA) {
                                next();
                                args.add(parseExpression(0));
                            }
                        }
                        if (next().kind() != Kind.RPAREN) throw new ExprException("expected ')' after args to " + name);
                        return Functions.build(name, args);
                    }
                    String key = name.toLowerCase(Locale.ROOT);
                    return vars -> vars.getOrDefault(key, 0.0);
                }
                default -> throw new ExprException("unexpected '" + t.text() + "' at " + t.pos() + " in: " + src);
            }
        }

        private static Node binary(String op, Node a, Node b) {
            return switch (op) {
                case "+" -> vars -> a.eval(vars) + b.eval(vars);
                case "-" -> vars -> a.eval(vars) - b.eval(vars);
                case "*" -> vars -> a.eval(vars) * b.eval(vars);
                case "/" -> vars -> {
                    double d = b.eval(vars);
                    return d == 0 ? 0 : a.eval(vars) / d;
                };
                case "%" -> vars -> {
                    double d = b.eval(vars);
                    return d == 0 ? 0 : a.eval(vars) % d;
                };
                case "^" -> vars -> Math.pow(a.eval(vars), b.eval(vars));
                case "<" -> vars -> a.eval(vars) < b.eval(vars) ? 1 : 0;
                case "<=" -> vars -> a.eval(vars) <= b.eval(vars) ? 1 : 0;
                case ">" -> vars -> a.eval(vars) > b.eval(vars) ? 1 : 0;
                case ">=" -> vars -> a.eval(vars) >= b.eval(vars) ? 1 : 0;
                case "==" -> vars -> a.eval(vars) == b.eval(vars) ? 1 : 0;
                case "!=" -> vars -> a.eval(vars) != b.eval(vars) ? 1 : 0;
                case "&&" -> vars -> (a.eval(vars) != 0 && b.eval(vars) != 0) ? 1 : 0;
                case "||" -> vars -> (a.eval(vars) != 0 || b.eval(vars) != 0) ? 1 : 0;
                default -> vars -> 0;
            };
        }
    }

    // ---------------- functions ----------------

    private static final class Functions {
        static Node build(String rawName, List<Node> a) throws ExprException {
            String name = rawName.toUpperCase(Locale.ROOT);
            int n = a.size();
            return switch (name) {
                case "MIN" -> requireAtLeast(name, a, 1, vars -> {
                    double m = Double.MAX_VALUE;
                    for (Node node : a) m = Math.min(m, node.eval(vars));
                    return m;
                });
                case "MAX" -> requireAtLeast(name, a, 1, vars -> {
                    double m = -Double.MAX_VALUE;
                    for (Node node : a) m = Math.max(m, node.eval(vars));
                    return m;
                });
                case "CLAMP" -> require(name, n, 3, vars ->
                        Math.max(a.get(1).eval(vars), Math.min(a.get(2).eval(vars), a.get(0).eval(vars))));
                case "IF" -> require(name, n, 3, vars ->
                        a.get(0).eval(vars) != 0 ? a.get(1).eval(vars) : a.get(2).eval(vars));
                case "FLOOR" -> require(name, n, 1, vars -> Math.floor(a.get(0).eval(vars)));
                case "CEIL" -> require(name, n, 1, vars -> Math.ceil(a.get(0).eval(vars)));
                case "ROUND" -> require(name, n, 1, vars -> (double) Math.round(a.get(0).eval(vars)));
                case "ABS" -> require(name, n, 1, vars -> Math.abs(a.get(0).eval(vars)));
                case "SQRT" -> require(name, n, 1, vars -> Math.sqrt(Math.max(0, a.get(0).eval(vars))));
                case "POW" -> require(name, n, 2, vars -> Math.pow(a.get(0).eval(vars), a.get(1).eval(vars)));
                case "LOG" -> require(name, n, 1, vars -> Math.log(Math.max(1e-9, a.get(0).eval(vars))));
                case "EXP" -> require(name, n, 1, vars -> Math.exp(a.get(0).eval(vars)));
                case "SIGN" -> require(name, n, 1, vars -> Math.signum(a.get(0).eval(vars)));
                // Diminishing returns: full value up to `soft`, then `rate` of the remainder.
                case "SOFTCAP" -> require(name, n, 3, vars -> {
                    double v = a.get(0).eval(vars);
                    double soft = a.get(1).eval(vars);
                    double rate = a.get(2).eval(vars);
                    return v <= soft ? v : soft + (v - soft) * rate;
                });
                default -> throw new ExprException("unknown function '" + rawName + "'");
            };
        }

        private static Node require(String name, int got, int want, Node node) throws ExprException {
            if (got != want) throw new ExprException(name + "() expects " + want + " argument(s), got " + got);
            return node;
        }

        private static Node requireAtLeast(String name, List<Node> args, int want, Node node) throws ExprException {
            if (args.size() < want) throw new ExprException(name + "() expects at least " + want + " argument(s)");
            return node;
        }
    }
}
