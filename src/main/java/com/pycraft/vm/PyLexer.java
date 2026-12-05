package com.pycraft.vm;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;

public final class PyLexer {

    public enum Type {
        NUMBER, STRING, FSTRING, IDENT,
        // Keywords
        IF, ELIF, ELSE, WHILE, FOR, IN, DEF, CLASS, RETURN, BREAK, CONTINUE, PASS,
        TRY, EXCEPT, AS, RAISE, DEL,
        IMPORT, FROM, TRUE, FALSE, NONE, AND, OR, NOT,
        // Operators & delimiters
        PLUS, MINUS, STAR, STAR_STAR, SLASH, FLOOR_DIV, PERCENT,
        EQ, EQ_EQ, NOT_EQ, LT, LT_EQ, GT, GT_EQ,
        PLUS_EQ, MINUS_EQ, STAR_EQ, SLASH_EQ,
        LPAREN, RPAREN, LBRACKET, RBRACKET, LBRACE, RBRACE,
        COMMA, COLON, DOT,
        // Structure
        NEWLINE, INDENT, DEDENT, EOF
    }

    public record Token(Type type, String text, int line) {}

    private static final Map<String, Type> KEYWORDS = Map.ofEntries(
            Map.entry("if", Type.IF),
            Map.entry("elif", Type.ELIF),
            Map.entry("else", Type.ELSE),
            Map.entry("while", Type.WHILE),
            Map.entry("for", Type.FOR),
            Map.entry("in", Type.IN),
            Map.entry("def", Type.DEF),
            Map.entry("class", Type.CLASS),
            Map.entry("return", Type.RETURN),
            Map.entry("break", Type.BREAK),
            Map.entry("continue", Type.CONTINUE),
            Map.entry("pass", Type.PASS),
            Map.entry("try", Type.TRY),
            Map.entry("except", Type.EXCEPT),
            Map.entry("as", Type.AS),
            Map.entry("raise", Type.RAISE),
            Map.entry("del", Type.DEL),
            Map.entry("import", Type.IMPORT),
            Map.entry("from", Type.FROM),
            Map.entry("True", Type.TRUE),
            Map.entry("False", Type.FALSE),
            Map.entry("None", Type.NONE),
            Map.entry("and", Type.AND),
            Map.entry("or", Type.OR),
            Map.entry("not", Type.NOT)
    );

    public static List<Token> tokenize(String source) {
        List<Token> tokens = new ArrayList<>();
        Deque<Integer> indentStack = new ArrayDeque<>();
        indentStack.push(0);

        String[] rawLines = source.replace("\r\n", "\n").replace("\r", "\n").split("\n", -1);
        int bracketDepth = 0;

        for (int lineIdx = 0; lineIdx < rawLines.length; lineIdx++) {
            String line = rawLines[lineIdx];
            int lineNum = lineIdx + 1;

            int i = 0;
            int indent = 0;
            while (i < line.length()) {
                char c = line.charAt(i);
                if (c == ' ') {
                    indent++;
                    i++;
                } else if (c == '\t') {
                    indent += 4;
                    i++;
                } else {
                    break;
                }
            }

            // Skip blank lines and comment-only lines
            if (i >= line.length() || line.charAt(i) == '#') {
                continue;
            }

            if (bracketDepth == 0) {
                int current = indentStack.peek();
                if (indent > current) {
                    indentStack.push(indent);
                    tokens.add(new Token(Type.INDENT, "", lineNum));
                } else {
                    while (indent < indentStack.peek()) {
                        indentStack.pop();
                        tokens.add(new Token(Type.DEDENT, "", lineNum));
                    }
                    if (indent != indentStack.peek()) {
                        throw new PyException("IndentationError at line " + lineNum);
                    }
                }
            }

            while (i < line.length()) {
                char c = line.charAt(i);
                if (c == ' ' || c == '\t') {
                    i++;
                    continue;
                }
                if (c == '#') {
                    break;
                }

                // f-string literal: f"..." or f'...'
                if ((c == 'f' || c == 'F') && i + 1 < line.length() && (line.charAt(i + 1) == '"' || line.charAt(i + 1) == '\'')) {
                    i++;
                    char quote = line.charAt(i++);
                    StringBuilder sb = new StringBuilder();
                    int braceDepth = 0;
                    while (i < line.length()) {
                        char ch = line.charAt(i);
                        if (ch == quote && braceDepth == 0) break;
                        i++;
                        if (ch == '{') braceDepth++;
                        else if (ch == '}' && braceDepth > 0) braceDepth--;
                        if (ch == '\\' && i < line.length()) {
                            char esc = line.charAt(i++);
                            sb.append(switch (esc) {
                                case 'n' -> '\n';
                                case 't' -> '\t';
                                case '\\' -> '\\';
                                case '"' -> '"';
                                case '\'' -> '\'';
                                default -> esc;
                            });
                        } else {
                            sb.append(ch);
                        }
                    }
                    if (i >= line.length()) {
                        throw new PyException("SyntaxError: unterminated f-string at line " + lineNum);
                    }
                    i++;
                    tokens.add(new Token(Type.FSTRING, sb.toString(), lineNum));
                    continue;
                }

                // String literal
                if (c == '"' || c == '\'') {
                    char quote = c;
                    i++;
                    StringBuilder sb = new StringBuilder();
                    while (i < line.length() && line.charAt(i) != quote) {
                        char ch = line.charAt(i++);
                        if (ch == '\\' && i < line.length()) {
                            char esc = line.charAt(i++);
                            sb.append(switch (esc) {
                                case 'n' -> '\n';
                                case 't' -> '\t';
                                case '\\' -> '\\';
                                case '"' -> '"';
                                case '\'' -> '\'';
                                default -> esc;
                            });
                        } else {
                            sb.append(ch);
                        }
                    }
                    if (i >= line.length()) {
                        throw new PyException("SyntaxError: unterminated string at line " + lineNum);
                    }
                    i++; // closing quote
                    tokens.add(new Token(Type.STRING, sb.toString(), lineNum));
                    continue;
                }

                // Number literal
                if (Character.isDigit(c)) {
                    int start = i;
                    boolean hasDot = false;
                    while (i < line.length()) {
                        char ch = line.charAt(i);
                        if (Character.isDigit(ch)) {
                            i++;
                        } else if (ch == '.' && !hasDot && i + 1 < line.length() && Character.isDigit(line.charAt(i + 1))) {
                            hasDot = true;
                            i++;
                        } else {
                            break;
                        }
                    }
                    tokens.add(new Token(Type.NUMBER, line.substring(start, i), lineNum));
                    continue;
                }

                // Identifier / keyword
                if (Character.isLetter(c) || c == '_') {
                    int start = i;
                    while (i < line.length() && (Character.isLetterOrDigit(line.charAt(i)) || line.charAt(i) == '_')) {
                        i++;
                    }
                    String word = line.substring(start, i);
                    Type kw = KEYWORDS.get(word);
                    tokens.add(new Token(kw != null ? kw : Type.IDENT, word, lineNum));
                    continue;
                }

                // Two-char operators
                if (i + 1 < line.length()) {
                    String two = line.substring(i, i + 2);
                    Type twoType = switch (two) {
                        case "==" -> Type.EQ_EQ;
                        case "!=" -> Type.NOT_EQ;
                        case "<=" -> Type.LT_EQ;
                        case ">=" -> Type.GT_EQ;
                        case "//" -> Type.FLOOR_DIV;
                        case "**" -> Type.STAR_STAR;
                        case "+=" -> Type.PLUS_EQ;
                        case "-=" -> Type.MINUS_EQ;
                        case "*=" -> Type.STAR_EQ;
                        case "/=" -> Type.SLASH_EQ;
                        default -> null;
                    };
                    if (twoType != null) {
                        tokens.add(new Token(twoType, two, lineNum));
                        i += 2;
                        continue;
                    }
                }

                // Single-char operators & delimiters
                Type singleType = switch (c) {
                    case '+' -> Type.PLUS;
                    case '-' -> Type.MINUS;
                    case '*' -> Type.STAR;
                    case '/' -> Type.SLASH;
                    case '%' -> Type.PERCENT;
                    case '=' -> Type.EQ;
                    case '<' -> Type.LT;
                    case '>' -> Type.GT;
                    case '(' -> { bracketDepth++; yield Type.LPAREN; }
                    case ')' -> { bracketDepth = Math.max(0, bracketDepth - 1); yield Type.RPAREN; }
                    case '[' -> { bracketDepth++; yield Type.LBRACKET; }
                    case ']' -> { bracketDepth = Math.max(0, bracketDepth - 1); yield Type.RBRACKET; }
                    case '{' -> { bracketDepth++; yield Type.LBRACE; }
                    case '}' -> { bracketDepth = Math.max(0, bracketDepth - 1); yield Type.RBRACE; }
                    case ',' -> Type.COMMA;
                    case ':' -> Type.COLON;
                    case '.' -> Type.DOT;
                    default -> throw new PyException("SyntaxError: unexpected character '" + c + "' at line " + lineNum);
                };
                tokens.add(new Token(singleType, String.valueOf(c), lineNum));
                i++;
            }

            if (bracketDepth == 0) {
                tokens.add(new Token(Type.NEWLINE, "\\n", lineNum));
            }
        }

        while (indentStack.size() > 1) {
            indentStack.pop();
            tokens.add(new Token(Type.DEDENT, "", rawLines.length));
        }
        tokens.add(new Token(Type.EOF, "", rawLines.length));
        return tokens;
    }
}
