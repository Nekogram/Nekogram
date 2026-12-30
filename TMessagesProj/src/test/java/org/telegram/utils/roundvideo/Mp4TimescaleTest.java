package org.telegram.utils.roundvideo;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

public class Mp4TimescaleTest {

    private static byte[] box(String type, byte[]... children) throws IOException {
        final ByteArrayOutputStream body = new ByteArrayOutputStream();
        for (byte[] c : children) {
            body.write(c);
        }
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        final DataOutputStream data = new DataOutputStream(out);
        data.writeInt(8 + body.size());
        data.writeBytes(type);
        data.write(body.toByteArray());
        return out.toByteArray();
    }

    private static byte[] raw(int... ints) throws IOException {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        final DataOutputStream data = new DataOutputStream(out);
        for (int i : ints) {
            data.writeInt(i);
        }
        return out.toByteArray();
    }

    private static int fourcc(String s) {
        return (s.charAt(0) << 24) | (s.charAt(1) << 16) | (s.charAt(2) << 8) | s.charAt(3);
    }

    private static byte[] trak(String handler, int version, int timescale) throws IOException {
        final byte[] mdhd = version == 1
                ? raw(1 << 24, 0, 0, 0, 0, timescale, 0, 0, 0)
                : raw(0, 0, 0, timescale, 0, 0);
        return box("trak", box("tkhd", raw(0, 0, 0)), box("mdia", box("mdhd", mdhd), box("hdlr", raw(0, 0, fourcc(handler), 0, 0, 0))));
    }

    private static File write(byte[]... boxes) throws IOException {
        final File file = File.createTempFile("timescale", ".mp4");
        file.deleteOnExit();
        try (FileOutputStream out = new FileOutputStream(file)) {
            for (byte[] b : boxes) {
                out.write(b);
            }
        }
        return file;
    }

    @Test
    public void videoTrackAfterAudio() throws IOException {
        final File file = write(box("ftyp", raw(0, 0)), box("moov", box("mvhd", raw(0, 0, 0, 1000, 0)), trak("soun", 0, 48000), trak("vide", 0, 90000)), box("mdat", raw(1, 2, 3)));
        assertEquals(90000, Mp4Timescale.read(file));
    }

    @Test
    public void version1Header() throws IOException {
        assertEquals(30, Mp4Timescale.read(write(box("moov", trak("vide", 1, 30)))));
    }

    @Test
    public void moovAtTheEnd() throws IOException {
        assertEquals(600, Mp4Timescale.read(write(box("ftyp", raw(0)), box("mdat", new byte[1000]), box("moov", trak("vide", 0, 600)))));
    }

    @Test
    public void trackDuration() throws IOException {
        final byte[] version0 = box("trak", box("mdia", box("mdhd", raw(0, 0, 0, 90000, 273600, 0)), box("hdlr", raw(0, 0, fourcc("vide"), 0, 0, 0))));
        assertArrayEquals(new long[]{90000, 3040}, Mp4Timescale.readTrack(write(box("moov", version0))));
        final byte[] version1 = box("trak", box("mdia", box("mdhd", raw(1 << 24, 0, 0, 0, 0, 1000, 0, 4500, 0)), box("hdlr", raw(0, 0, fourcc("vide"), 0, 0, 0))));
        assertArrayEquals(new long[]{1000, 4500}, Mp4Timescale.readTrack(write(box("moov", version1))));
    }

    @Test
    public void missingOrTruncated() throws IOException {
        assertEquals(0, Mp4Timescale.read(null));
        assertEquals(0, Mp4Timescale.read(write(box("ftyp", raw(0)), box("mdat", new byte[16]))));
        final byte[] moov = box("moov", trak("vide", 0, 600));
        final byte[] cut = new byte[moov.length - 10];
        System.arraycopy(moov, 0, cut, 0, cut.length);
        assertEquals(0, Mp4Timescale.read(write(cut)));
    }
}
