    package controller;

    import batch.BatchMain;

    import java.util.Arrays;

    public class MainLauncher {
        public static void main(String[] args) throws Exception {
            // headless mode: --batch <scenario.properties> [key=value ...]
            if (args.length > 0 && args[0].equals("--batch")) {
                BatchMain.main(Arrays.copyOfRange(args, 1, args.length));
                return;
            }
            Main.main(args);
        }
    }
