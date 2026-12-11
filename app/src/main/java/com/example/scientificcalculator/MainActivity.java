package com.example.scientificcalculator;

import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    TextView tvExpr, tvResult;
    Button btnMode;
    StringBuilder expr = new StringBuilder();
    boolean degrees = true;
    boolean justEvaluated = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        tvExpr = findViewById(R.id.tv_expr);
        tvResult = findViewById(R.id.tv_result);
        btnMode = findViewById(R.id.btn_mode);
    }

    // Every button in the XML calls this method
    public void onKey(View v) {
        String key = ((Button) v).getText().toString();

        switch (key) {
            case "C":                       // reset
                expr.setLength(0);
                tvExpr.setText("");
                tvResult.setText("0");
                justEvaluated = false;
                return;
            case "DEL":
                deleteLast();
                break;
            case "DEG":
            case "RAD":
                degrees = !degrees;
                btnMode.setText(degrees ? "DEG" : "RAD");
                return;
            case "=":
                calculate();
                return;
            default:
                addKey(key);
        }
        tvExpr.setText(expr.toString());
    }

    private void addKey(String key) {
        boolean continues = key.equals("+") || key.equals("-") || key.equals("*")
                || key.equals("/") || key.equals("^") || key.equals("!")
                || key.equals("%") || key.equals("x^2") || key.equals(")");

        // After "=", typing a number starts a new calculation
        if (justEvaluated && !continues) expr.setLength(0);
        justEvaluated = false;

        String text;
        switch (key) {
            case "sin": case "cos": case "tan":
            case "asin": case "acos": case "atan":
            case "ln": case "log": case "sqrt": case "exp": case "abs":
                text = key + "(";
                break;
            case "x^2":
                text = "^2";
                break;
            default:
                text = key;
        }
        expr.append(text);
    }

    private void deleteLast() {
        justEvaluated = false;
        int len = expr.length();
        if (len == 0) return;
        char last = expr.charAt(len - 1);
        int cut = 1;
        if (last == '(' || Character.isLetter(last)) {
            int i = (last == '(') ? len - 1 : len;
            while (i > 0 && Character.isLetter(expr.charAt(i - 1))) i--;   // removes "sin(" in one go
            cut = len - i;
            if (cut == 0) cut = 1;
        }
        expr.setLength(len - cut);
    }

    private void calculate() {
        if (expr.length() == 0) return;
        String shown = expr.toString();
        try {
            double r = new Parser(shown, degrees).parse();
            String s = format(r);
            tvExpr.setText(shown + " =");
            tvResult.setText(s);
            expr.setLength(0);
            if (!s.contains("E")) {
                expr.append(r < 0 ? "(" + s + ")" : s);   // lets you keep calculating with the answer
            }
            justEvaluated = true;
        } catch (Exception e) {
            tvResult.setText("Error");
            justEvaluated = false;
        }
    }

    private String format(double r) {
        if (Double.isNaN(r) || Double.isInfinite(r)) throw new ArithmeticException("Math error");
        if (Math.abs(r) < 1e-12) return "0";
        if (Math.abs(r) >= 1e12 || Math.abs(r) < 1e-6) {
            return String.format(Locale.US, "%.6E", r);
        }
        BigDecimal bd = new BigDecimal(r).round(new MathContext(10)).stripTrailingZeros();
        return bd.toPlainString();
    }

    // ---------- Expression parser (does the maths) ----------
    static class Parser {
        final String s;
        final boolean deg;
        int pos = 0;

        Parser(String s, boolean deg) {
            this.s = s;
            this.deg = deg;
        }

        double parse() {
            double v = expression();
            if (pos < s.length()) throw new RuntimeException("Syntax error");
            return v;
        }

        char peek() {
            return pos < s.length() ? s.charAt(pos) : '\0';
        }

        boolean eat(char c) {
            if (peek() == c) {
                pos++;
                return true;
            }
            return false;
        }

        double expression() {                       // + and -
            double v = term();
            while (true) {
                if (eat('+')) v += term();
                else if (eat('-')) v -= term();
                else return v;
            }
        }

        double term() {                             // * and /
            double v = unary();
            while (true) {
                if (eat('*')) {
                    v *= unary();
                } else if (eat('/')) {
                    double d = unary();
                    if (d == 0) throw new ArithmeticException("Divide by zero");
                    v /= d;
                } else if (Character.isLetter(peek()) || peek() == '(') {
                    v *= unary();                   // implicit multiply: 2pi, 3(4)
                } else {
                    return v;
                }
            }
        }

        double unary() {                            // +x and -x
            if (eat('-')) return -unary();
            if (eat('+')) return unary();
            return power();
        }

        double power() {                            // x^y
            double base = postfix();
            if (eat('^')) {
                double exponent = unary();
                return Math.pow(base, exponent);
            }
            return base;
        }

        double postfix() {                          // x! and x%
            double v = primary();
            while (true) {
                if (eat('!')) v = factorial(v);
                else if (eat('%')) v /= 100;
                else return v;
            }
        }

        double primary() {
            char c = peek();

            if (eat('(')) {
                double v = expression();
                if (!eat(')') && pos < s.length()) throw new RuntimeException("Missing )");
                return v;
            }

            if (Character.isDigit(c) || c == '.') {
                int start = pos;
                while (Character.isDigit(peek()) || peek() == '.') pos++;
                return Double.parseDouble(s.substring(start, pos));
            }

            if (Character.isLetter(c)) {
                int start = pos;
                while (Character.isLetter(peek())) pos++;
                String name = s.substring(start, pos);

                if (name.equals("pi")) return Math.PI;
                if (name.equals("e")) return Math.E;

                if (!eat('(')) throw new RuntimeException("Syntax error");
                double arg = expression();
                if (!eat(')') && pos < s.length()) throw new RuntimeException("Missing )");
                return apply(name, arg);
            }
            throw new RuntimeException("Syntax error");
        }

        double toRad(double a) {
            return deg ? Math.toRadians(a) : a;
        }

        double fromRad(double a) {
            return deg ? Math.toDegrees(a) : a;
        }

        double apply(String f, double a) {
            switch (f) {
                case "sin":
                    return Math.sin(toRad(a));
                case "cos":
                    return Math.cos(toRad(a));
                case "tan":
                    if (Math.abs(Math.cos(toRad(a))) < 1e-12) throw new ArithmeticException("Undefined");
                    return Math.tan(toRad(a));
                case "asin":
                    if (a < -1 || a > 1) throw new ArithmeticException("Domain error");
                    return fromRad(Math.asin(a));
                case "acos":
                    if (a < -1 || a > 1) throw new ArithmeticException("Domain error");
                    return fromRad(Math.acos(a));
                case "atan":
                    return fromRad(Math.atan(a));
                case "ln":
                    if (a <= 0) throw new ArithmeticException("Domain error");
                    return Math.log(a);
                case "log":
                    if (a <= 0) throw new ArithmeticException("Domain error");
                    return Math.log10(a);
                case "sqrt":
                    if (a < 0) throw new ArithmeticException("Domain error");
                    return Math.sqrt(a);
                case "exp":
                    return Math.exp(a);
                case "abs":
                    return Math.abs(a);
                default:
                    throw new RuntimeException("Unknown function");
            }
        }

        double factorial(double n) {
            if (n < 0 || n != Math.floor(n) || n > 170) throw new ArithmeticException("Domain error");
            double r = 1;
            for (int i = 2; i <= n; i++) r *= i;
            return r;
        }
    }
}