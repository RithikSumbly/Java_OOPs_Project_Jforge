package lab;

import java.util.Scanner;

public class NumberLab {
    public static void main(String[] args) {
        try (Scanner keyboard = new Scanner(System.in)) {
            System.out.print("Number: ");
            int number = keyboard.nextInt();
            System.out.println(Factorial.of(number));
        }
    }
}
