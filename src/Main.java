public class Main {
    private static final int INCREMENT_PER_THREAD = 10_000_000;
    public static void main(String[] args) {
        int[] threadcount = {2, 4, 8};
        for (int count: threadcount){
            UnsafeCounter unsafeCounter = new UnsafeCounter();
            runTest("Unsafe", unsafeCounter, count);

            SynchronizedCounter synchronizedCounter = new SynchronizedCounter();
            runTest("Synchronized", synchronizedCounter, count);

            AtomicCounter atomicCounter = new AtomicCounter();
            runTest("Atomic Counter", atomicCounter, count);

            AdderCounter adderCounter = new AdderCounter();
            runTest("LongAdder", adderCounter, count);
        }
    }
    private static void runTest(String name, Counter counter, int threadcount){
        //Step 1: Create worker list
        Thread[] worker = createWorkers(counter, threadcount);

        //Step 2: Take the start time
        long startTime = System.nanoTime();

        //Step 3: Start all thread
        startWorker(worker);

        //Step 4: Join all thread
        waitWorker(worker);

        //Step 5: Take the end time and calculate the deltaTime that is between startTime and endTime
        long endTime = System.nanoTime();
        long deltaTime = (endTime-startTime)/1000000;

        //Step 6: Declare the expected value and actual value
        int expectedValue = threadcount*INCREMENT_PER_THREAD;
        int actualValue = counter.get();

        //Step 7: print
        print(name, expectedValue, actualValue, deltaTime, threadcount);
        System.out.println();
    }
    private static Thread[] createWorkers(Counter counter, int threadcount){
        Thread[] res = new Thread[threadcount];

        for (int i = 0; i < threadcount; i++) {
            res[i] = new Thread(() ->{
                for (int j = 0; j < INCREMENT_PER_THREAD; j++) {
                    counter.increment();
                }
            }, "Worker-"+(i+1));
        }
        return res;
    }
    private static void startWorker(Thread[] worker){
        for (int i = 0; i < worker.length; i++) {
            worker[i].start();
        }
    }
    private static void waitWorker(Thread[] worker){
        for (int i = 0; i < worker.length; i++) {
            try {
                worker[i].join();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }
    private static void print(String name, int expected, int actual, long deltaTime, int threadcount){
        String status;
        if (expected==actual){
            status = "OKE";
        }else{
            status = "FAILED";
        }
        System.out.println(
            status + "Thread Count: " + threadcount + "\n" +  
            "Method Name: " + name + " " +
            ",Expected Value: " + expected + " " + 
            ",Actual Value: " + actual + " " +
            ",Delta Timming: " + deltaTime
        );
    }
}
