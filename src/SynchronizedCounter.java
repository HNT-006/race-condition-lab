public class SynchronizedCounter implements Counter{
    private int counter = 0;
    @Override
    public synchronized void increment() {
        // TODO Auto-generated method stub
        counter++;
    }
    @Override
    public int get() {
        return counter;
    }
}
