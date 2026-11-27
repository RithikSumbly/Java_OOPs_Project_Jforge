package lab;

public final class Factorial {
    private Factorial() {}

    public static long of(int number) {
        if (number < 0 || number > 20) {
            throw new IllegalArgumentException("Enter an integer from 0 to 20.");
        }
        long product = 1;
        for (int i = 2; i <= number; i++) {
            product *= i;
        }
        return product;
    }
}
