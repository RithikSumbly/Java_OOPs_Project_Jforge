public class Counter {
    public static void main(String[] args) throws InterruptedException {
        int tick = 0;
        while (true) {
            System.out.println("Tick " + tick++);
            Thread.sleep(500);
        }
    }
}
