import java.io.FileReader;
import java.math.BigInteger;
import java.util.*;
import org.json.simple.JSONObject;
import org.json.simple.parser.JSONParser;

public class ComputeC {

    static final class Fraction {
        BigInteger num; // numerator
        BigInteger den; // denominator (always > 0)

        Fraction(BigInteger n, BigInteger d) {
            if (d.signum() == 0) throw new ArithmeticException("denominator zero");
            if (d.signum() < 0) { n = n.negate(); d = d.negate(); }
            BigInteger g = n.gcd(d);
            if (!g.equals(BigInteger.ONE)) { n = n.divide(g); d = d.divide(g); }
            this.num = n; this.den = d;
        }

        static Fraction of(BigInteger n) { return new Fraction(n, BigInteger.ONE); }

        Fraction add(Fraction o) {
            BigInteger n = this.num.multiply(o.den).add(o.num.multiply(this.den));
            BigInteger d = this.den.multiply(o.den);
            return new Fraction(n, d);
        }

        Fraction mul(Fraction o) { return new Fraction(this.num.multiply(o.num), this.den.multiply(o.den)); }

        Fraction mul(BigInteger k) { return new Fraction(this.num.multiply(k), this.den); }

        Fraction div(Fraction o) {
            if (o.num.signum() == 0) throw new ArithmeticException("divide by zero");
            return new Fraction(this.num.multiply(o.den), this.den.multiply(o.num));
        }

        boolean isInteger() { return this.den.equals(BigInteger.ONE); }

        @Override public String toString() { return isInteger() ? num.toString() : (num + "/" + den); }
    }

    static BigInteger parseInBase(String baseStr, String digits) {
        BigInteger B = new BigInteger(baseStr); // base can be enormous
        BigInteger acc = BigInteger.ZERO;
        for (int i = 0; i < digits.length(); i++) {
            int dv = digitValue(digits.charAt(i));
            if (B.compareTo(BigInteger.valueOf(dv + 1L)) < 0) {
                throw new IllegalArgumentException("Digit '" + digits.charAt(i) +
                        "' (=" + dv + ") is not valid for base " + B);
            }
            acc = acc.multiply(B).add(BigInteger.valueOf(dv));
        }
        return acc;
    }

    /** maps '0'..'9'->0..9, 'a'..'z'->10..35, 'A'..'Z'->36..61 */
    static int digitValue(char ch) {
        if (ch >= '0' && ch <= '9') return ch - '0';
        if (ch >= 'a' && ch <= 'z') return 10 + (ch - 'a');
        if (ch >= 'A' && ch <= 'Z') return 36 + (ch - 'A');
        throw new IllegalArgumentException("Unsupported digit char: " + ch);
    }

    static Fraction lagrangeAtZero(List<BigInteger> xs, List<BigInteger> ys) {
        int n = xs.size();
        if (n == 0) throw new IllegalArgumentException("no points");
        if (n != ys.size()) throw new IllegalArgumentException("x/y size mismatch");

        HashSet<BigInteger> seen = new HashSet<>();
        for (BigInteger x : xs) if (!seen.add(x)) throw new IllegalArgumentException("duplicate x: " + x);

        Fraction c = Fraction.of(BigInteger.ZERO);
        for (int i = 0; i < n; i++) {
            BigInteger xi = xs.get(i), yi = ys.get(i);
            Fraction Li0 = Fraction.of(BigInteger.ONE);
            for (int j = 0; j < n; j++) {
                if (j == i) continue;
                BigInteger xj = xs.get(j);
                BigInteger num = xj.negate();             // -xj
                BigInteger den = xi.subtract(xj);         // (xi - xj)
                Li0 = Li0.mul(new Fraction(num, den));
            }
            c = c.add(Li0.mul(yi));
        }
        return c;
    }

    static final class ReadResult {
        final List<BigInteger> xs;
        final List<BigInteger> ys;
        final int k;
        ReadResult(List<BigInteger> xs, List<BigInteger> ys, int k) { this.xs = xs; this.ys = ys; this.k = k; }
    }

    static ReadResult readPointsAndK(String path) throws Exception {
        JSONParser parser = new JSONParser();
        JSONObject root = (JSONObject) parser.parse(new FileReader(path));

        // get k if present
        int k = Integer.MAX_VALUE;
        Object keysObj = root.get("keys");
        if (keysObj instanceof JSONObject) {
            Object kObj = ((JSONObject) keysObj).get("k");
            if (kObj != null) k = Integer.parseInt(kObj.toString());
        }

        List<BigInteger> xs = new ArrayList<>();
        List<BigInteger> ys = new ArrayList<>();

        for (Object kObj2 : root.keySet()) {
            String key = kObj2.toString();
            if ("keys".equals(key) || "n".equals(key) || "k".equals(key)) continue;
            if (!isIntegerString(key)) continue;

            BigInteger x = new BigInteger(key);
            Object val = root.get(key);
            if (!(val instanceof JSONObject)) throw new IllegalArgumentException("Point at x=" + key + " is not an object");

            JSONObject yObj = (JSONObject) val;
            String baseStr = getRequiredString(yObj, "base");
            String digits  = getRequiredString(yObj, "value");

            BigInteger y = parseInBase(baseStr, digits);
            xs.add(x); ys.add(y);
        }

        if (xs.isEmpty()) throw new IllegalArgumentException("No (x,y) points found in " + path);

        // sort by x and keep only first k (if k is specified and smaller)
        List<Integer> idx = new ArrayList<>();
        for (int i = 0; i < xs.size(); i++) idx.add(i);
        idx.sort(Comparator.comparing(xs::get));

        if (k == Integer.MAX_VALUE) k = xs.size();
        if (k > xs.size()) throw new IllegalArgumentException("k=" + k + " exceeds number of points=" + xs.size());

        List<BigInteger> xsK = new ArrayList<>(k);
        List<BigInteger> ysK = new ArrayList<>(k);
        for (int i = 0; i < k; i++) {
            int t = idx.get(i);
            xsK.add(xs.get(t)); ysK.add(ys.get(t));
        }

        return new ReadResult(xsK, ysK, k);
    }

    static boolean isIntegerString(String s) {
        int i = 0, n = s.length();
        if (n == 0) return false;
        if (s.charAt(0) == '-') { if (n == 1) return false; i = 1; }
        for (; i < n; i++) if (!Character.isDigit(s.charAt(i))) return false;
        return true;
    }

    static String getRequiredString(JSONObject obj, String key) {
        Object v = obj.get(key);
        if (v == null) throw new IllegalArgumentException("Missing field: " + key);
        return v.toString();
    }

    //Main
    public static void main(String[] args) {
        if (args.length == 0) {
            System.err.println("Usage: java ComputeC <jsonFile1> [<jsonFile2> ...]");
            System.err.println("Prints c = P(0) for each file.");
            return;
        }

        for (String path : args) {
            try {
                ReadResult rr = readPointsAndK(path);
                Fraction c = lagrangeAtZero(rr.xs, rr.ys);
                System.out.println(c.toString());
            } catch (Exception e) {
                System.out.println("ERROR processing " + path + ": " + e.getMessage());
            }
        }
    }
}
