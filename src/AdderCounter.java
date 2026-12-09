import java.util.concurrent.atomic.LongAdder;

public class AdderCounter implements Counter {
    private final LongAdder adder = new LongAdder();

    @Override
    public void increment() { adder.increment(); }

    @Override
    public int get() { return adder.intValue(); }   // ép về int cho khớp interface
}