import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Properties;
import java.util.Random;

/**
 * Simulates sensors that send measurements over UDP as defined in docs/protocol.md.
 *
 * Written independently from sensor-service on purpose: like a real device, it shares nothing
 * with the server except the ICD. A misunderstanding of the format in one side therefore cannot
 * hide the same misunderstanding in the other.
 *
 * Each sensor keeps its boot counter in a state file, like a real device keeps it in non-volatile
 * memory: every start of the simulator (and every simulated restart) is a new boot.
 *
 * Run (Java 21, no build step):
 *   java simulator/SensorSimulator.java
 *   java simulator/SensorSimulator.java --sensors 1,2,3 --interval-ms 500 --drop 0.1
 *   java simulator/SensorSimulator.java --self-test
 *
 * Options:
 *   --host <name>             target host (default localhost)
 *   --port <n>                target UDP port (default 9876)
 *   --sensors <ids>           comma separated sensor ids (default 27,28,29)
 *   --interval-ms <n>         time between rounds (default 1000)
 *   --count <n>               rounds to send, 0 = forever (default 0)
 *   --drop <p>                probability a packet is lost (default 0)
 *   --duplicate <p>           probability a packet is sent twice
 *   --reorder <p>             probability a packet is held back and sent after the next one
 *   --corrupt <p>             probability the magic is broken
 *   --restart-after <n>       a sensor restarts every n packets, 0 = never: the boot counter
 *                             increases and the sequence starts again from 1
 *   --protocol-version <n>    1 or 2 (default 2); version 1 has no boot counter
 *   --state-file <path>       where boot counters are kept (default boot-counters.properties in the
 *                             working directory)
 *   --self-test               check the encoder against the ICD example packets and exit
 */
public class SensorSimulator {

    // ---- Protocol constants (docs/protocol.md) ----
    static final int MAGIC = 0x5346;
    static final int TYPE_MEASUREMENT = 1;
    static final int PAYLOAD_SIZE = 16;
    static final int PACKET_SIZE_V1 = 31;
    static final int PACKET_SIZE_V2 = 35;

    // ICD section 3 examples: sensor 42, boot 3 (v2 only), sequence 7, 2026-01-01T00:00:00Z, value 21.5
    static final String ICD_EXAMPLE_V2_HEX =
            "534602000100100000002a0000000300000007" + "0000019b76daa800" + "4035800000000000";
    static final String ICD_EXAMPLE_V1_HEX =
            "534601000100100000002a00000007" + "0000019b76daa800" + "4035800000000000";

    /** Encodes one measurement packet exactly as described in the ICD. */
    static byte[] encode(int version, long sensorId, long bootCounter, long sequence, Instant timestamp,
            double value) {
        ByteBuffer buffer = ByteBuffer.allocate(version == 2 ? PACKET_SIZE_V2 : PACKET_SIZE_V1); // big-endian
        buffer.putShort((short) MAGIC);                 // uint16
        buffer.put((byte) version);                     // uint8
        buffer.putShort((short) TYPE_MEASUREMENT);      // uint16
        buffer.putShort((short) PAYLOAD_SIZE);          // uint16
        buffer.putInt((int) sensorId);                  // uint32
        if (version == 2) {
            buffer.putInt((int) bootCounter);           // uint32, v2 only
        }
        buffer.putInt((int) sequence);                  // uint32
        buffer.putLong(timestamp.toEpochMilli());       // int64
        buffer.putDouble(value);                        // float64
        return buffer.array();
    }

    /** State of one simulated sensor. */
    static final class Sensor {
        final long id;
        long bootCounter;
        long sequence;
        long sentSinceRestart;
        double value;
        byte[] heldBack; // packet delayed to simulate reordering

        Sensor(long id, double startValue) {
            this.id = id;
            this.value = startValue;
        }
    }

    /**
     * Boot counters of all simulated sensors, kept in a properties file (sensorId=bootCounter) so
     * that they survive a restart of the simulator.
     */
    static final class BootCounterStore {
        private final Path file;
        private final Properties counters = new Properties();

        BootCounterStore(Path file) throws IOException {
            this.file = file;
            if (Files.exists(file)) {
                try (Reader reader = Files.newBufferedReader(file)) {
                    counters.load(reader);
                }
            }
        }

        /** Simulates a boot: increases the stored counter (first boot = 1) and persists it. */
        long nextBoot(long sensorId) throws IOException {
            long next = Long.parseLong(counters.getProperty(String.valueOf(sensorId), "0")) + 1;
            counters.setProperty(String.valueOf(sensorId), String.valueOf(next));
            Path parent = file.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            try (Writer writer = Files.newBufferedWriter(file)) {
                counters.store(writer, "Boot counters of simulated sensors (sensorId=bootCounter)");
            }
            return next;
        }
    }

    public static void main(String[] args) throws Exception {
        Options o = Options.parse(args);

        if (o.selfTest) {
            System.exit(selfTest() ? 0 : 1);
        }

        BootCounterStore bootCounters = new BootCounterStore(o.stateFile);
        Random random = new Random();
        List<Sensor> sensors = new ArrayList<>();
        for (long id : o.sensorIds) {
            Sensor s = new Sensor(id, 15 + random.nextDouble() * 10); // start between 15 and 25
            boot(s, bootCounters, o.protocolVersion);
            sensors.add(s);
        }

        InetAddress address = InetAddress.getByName(o.host);
        System.out.printf("Sending protocol version %d to %s:%d, sensors %s, every %d ms%n",
                o.protocolVersion, o.host, o.port, Arrays.toString(o.sensorIds), o.intervalMs);

        try (DatagramSocket socket = new DatagramSocket()) {
            for (long round = 1; o.count == 0 || round <= o.count; round++) {
                for (Sensor s : sensors) {
                    if (o.restartAfter > 0 && s.sentSinceRestart >= o.restartAfter) {
                        boot(s, bootCounters, o.protocolVersion);
                    }

                    s.sequence++;
                    s.sentSinceRestart++;
                    s.value += (random.nextDouble() - 0.5); // random walk, +-0.5 per step

                    byte[] packet = encode(o.protocolVersion, s.id, s.bootCounter, s.sequence, Instant.now(),
                            s.value);
                    String line = String.format("sensor %d boot %d seq %d value %.2f",
                            s.id, s.bootCounter, s.sequence, s.value);

                    if (random.nextDouble() < o.corrupt) {
                        packet[0] = 0x12;
                        line += "  [CORRUPTED]";
                    }

                    if (random.nextDouble() < o.drop) {
                        System.out.println(line + "  [DROPPED]");
                        continue;
                    }

                    if (s.heldBack == null && random.nextDouble() < o.reorder) {
                        s.heldBack = packet;
                        System.out.println(line + "  [HELD BACK]");
                        continue;
                    }

                    send(socket, address, o.port, packet);
                    if (random.nextDouble() < o.duplicate) {
                        send(socket, address, o.port, packet);
                        line += "  [DUPLICATED]";
                    }
                    System.out.println(line);

                    if (s.heldBack != null) {
                        send(socket, address, o.port, s.heldBack);
                        s.heldBack = null;
                        System.out.printf("sensor %d held-back packet sent after newer one  [REORDERED]%n", s.id);
                    }
                }
                Thread.sleep(o.intervalMs);
            }
        }
    }

    /** Starts (or restarts) a sensor: new boot counter, sequence starts again from 1. */
    static void boot(Sensor s, BootCounterStore bootCounters, int protocolVersion) throws IOException {
        s.sequence = 0;
        s.sentSinceRestart = 0;
        if (protocolVersion == 2) {
            s.bootCounter = bootCounters.nextBoot(s.id);
            System.out.printf("sensor %d BOOTED (boot counter %d, sequence from 1)%n", s.id, s.bootCounter);
        } else {
            s.bootCounter = 0; // version 1 has no boot counter
            System.out.printf("sensor %d BOOTED (version 1: no boot counter, sequence from 1)%n", s.id);
        }
    }

    static void send(DatagramSocket socket, InetAddress address, int port, byte[] packet) throws Exception {
        socket.send(new DatagramPacket(packet, packet.length, address, port));
    }

    /** Golden-vector check: the encoder must produce the ICD examples byte for byte. */
    static boolean selfTest() {
        Instant timestamp = Instant.parse("2026-01-01T00:00:00Z");
        boolean v2 = check("v2", ICD_EXAMPLE_V2_HEX, encode(2, 42, 3, 7, timestamp, 21.5));
        boolean v1 = check("v1", ICD_EXAMPLE_V1_HEX, encode(1, 42, 0, 7, timestamp, 21.5));
        boolean ok = v1 && v2;
        System.out.println(ok ? "SELF-TEST PASSED" : "SELF-TEST FAILED");
        return ok;
    }

    static boolean check(String name, String expectedHex, byte[] actual) {
        String actualHex = HexFormat.of().formatHex(actual);
        boolean ok = actualHex.equals(expectedHex);
        System.out.println(name + " expected " + expectedHex);
        System.out.println(name + " actual   " + actualHex + (ok ? "  OK" : "  MISMATCH"));
        return ok;
    }

    /** Minimal "--key value" argument parsing. */
    static final class Options {
        String host = "localhost";
        int port = 9876;
        long[] sensorIds = { 27, 28, 29 };
        long intervalMs = 1000;
        long count = 0;
        double drop, duplicate, reorder, corrupt;
        long restartAfter = 0;
        int protocolVersion = 2;
        Path stateFile = Path.of("boot-counters.properties");
        boolean selfTest;

        static Options parse(String[] args) {
            Options o = new Options();
            for (int i = 0; i < args.length; i++) {
                String key = args[i];
                if (key.equals("--self-test")) {
                    o.selfTest = true;
                    continue;
                }
                if (i + 1 >= args.length) {
                    throw new IllegalArgumentException("Missing value for " + key);
                }
                String value = args[++i];
                switch (key) {
                    case "--host" -> o.host = value;
                    case "--port" -> o.port = Integer.parseInt(value);
                    case "--sensors" -> o.sensorIds = Arrays.stream(value.split(","))
                            .map(String::trim).mapToLong(Long::parseLong).toArray();
                    case "--interval-ms" -> o.intervalMs = Long.parseLong(value);
                    case "--count" -> o.count = Long.parseLong(value);
                    case "--drop" -> o.drop = Double.parseDouble(value);
                    case "--duplicate" -> o.duplicate = Double.parseDouble(value);
                    case "--reorder" -> o.reorder = Double.parseDouble(value);
                    case "--corrupt" -> o.corrupt = Double.parseDouble(value);
                    case "--restart-after" -> o.restartAfter = Long.parseLong(value);
                    case "--protocol-version" -> o.protocolVersion = Integer.parseInt(value);
                    case "--state-file" -> o.stateFile = Path.of(value);
                    default -> throw new IllegalArgumentException("Unknown option: " + key);
                }
            }
            if (o.protocolVersion != 1 && o.protocolVersion != 2) {
                throw new IllegalArgumentException("Unsupported protocol version: " + o.protocolVersion
                        + " (supported: 1, 2)");
            }
            return o;
        }
    }
}
