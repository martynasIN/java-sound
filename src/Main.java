import javax.sound.sampled.*;
import java.util.*;

/**
 * Ši programa sintezuoja ir atkuria paprastą melodiją („Happy Birthday“)
 * naudojant sinusinę bangą (sine wave).
 * Ji nenaudoja jokių garso failų – garsas generuojamas matematiškai realiu laiku.
 */
public class Main {

    // ======== BENDRI PARAMETRAI ========

    static final float SAMPLE_RATE = 44_100f;  // mėginių dažnis (44.1 kHz – CD kokybė)
    static final int VOLUME = 10_000;          // garso stiprumas (0–32767)
    static final int TEMPO_BPM = 120;          // tempas mušimais per minutę (beats per minute)
    static final double BEAT_MS = 60000.0 / TEMPO_BPM; // vienos ketvirtinės trukmė (ms)

    public static void main(String[] args) throws Exception {

        // ======== MELODIJOS APIBRĖŽIMAS ========
        // Kiekviena nata turi aukštį (pvz., G4) ir trukmę ketvirtinėmis (pvz., 1.0 = ♩)

        String[] notes = {
                "G4","G4","A4","G4","C5","B4",
                "G4","G4","A4","G4","D5","C5",
                "G4","G4","G5","E5","C5","B4","A4",
                "F5","F5","E5","C5","D5","C5"
        };

        double[] beats = { // kiekvienos natos trukmė (ketvirtinėmis)
                0.75,0.25,1.0,1.0,1.0,2.0,
                0.75,0.25,1.0,1.0,1.0,2.0,
                0.75,0.25,1.0,1.0,1.0,1.0,2.0,
                0.75,0.25,1.0,1.0,1.0,2.0
        };

        // Sugeneruojame PCM duomenis (raw garso mėginius)
        byte[] pcm = synthMelody(notes, beats);

        // Paleidžiame garsą per garso plokštę
        playPCM(pcm);
    }

    // ======== MELODIJOS SINTEZĖ ========

    /**
     * Sudaro visą melodiją sujungdamas pavienes natas į vieną didelį PCM buferį.
     * @param notes - natų sąrašas (pvz., "A4", "C5", "REST")
     * @param beats - atitinkamos trukmės ketvirtinėmis (pvz., 0.5, 1.0)
     */
    static byte[] synthMelody(String[] notes, double[] beats) {
        if (notes.length != beats.length)
            throw new IllegalArgumentException("Natos ir trukmės turi sutapti ilgiu");

        List<byte[]> chunks = new ArrayList<>();
        int totalBytes = 0;

        // Einame per visas natas
        for (int i = 0; i < notes.length; i++) {
            double durMs = beats[i] * BEAT_MS; // konvertuojame į milisekundes
            byte[] tone;

            // Jei nurodyta „REST“ – tyla
            if (notes[i].equalsIgnoreCase("REST"))
                tone = silence(durMs);
            else
                // Kitu atveju – sinuso banga pagal dažnį
                tone = sineTone(freq(notes[i]), durMs);

            chunks.add(tone);
            totalBytes += tone.length;
        }

        // Sujungiame visus garsų fragmentus į vieną masyvą
        byte[] out = new byte[totalBytes];
        int pos = 0;
        for (byte[] c : chunks) {
            System.arraycopy(c, 0, out, pos, c.length);
            pos += c.length;
        }
        return out;
    }

    // ======== GARSO SINUSO GENERAVIMAS ========

    /**
     * Sugeneruoja sinusinę bangą (pure tone) nurodyto dažnio ir trukmės.
     * Naudoja „attack“ ir „release“ fazes, kad garsas neklautų staigiai.
     */
    static byte[] sineTone(double freq, double durationMs) {
        // kiek mėginių reikia sugeneruoti
        int samples = (int) Math.round(SAMPLE_RATE * (durationMs / 1000.0));

        // 2 baitai kiekvienam mėginiui (16-bit, mono)
        byte[] data = new byte[samples * 2];

        double twoPiF = 2 * Math.PI * freq; // vieno ciklo kampas

        // Trumpas garsaus pradžios (attack) ir pabaigos (release) slopinimas
        int attack = (int) (SAMPLE_RATE * 0.005);  // pirmos 5 ms – garsėjimas
        int release = (int) (SAMPLE_RATE * 0.020); // paskutinės 20 ms – nutylėjimas

        for (int i = 0, p = 0; i < samples; i++) {
            double t = i / SAMPLE_RATE;  // laikas sekundėmis
            double env = 1.0;            // garso amplitudės „envelope“ (stiprumo kreivė)

            // taikome attack/release efektą
            if (i < attack)
                env = i / (double) attack;
            if (i > samples - release)
                env = Math.max(0, (samples - i) / (double) release);

            // sinusinė banga: sin(2πft)
            short s = (short) (Math.sin(twoPiF * t) * VOLUME * env);

            // įrašome į baitų masyvą little-endian formatu (žemasis baitas pirma)
            data[p++] = (byte) (s & 0xFF);
            data[p++] = (byte) ((s >> 8) & 0xFF);
        }
        return data;
    }

    /**
     * Sugeneruoja tylos fragmentą (visi mėginiai = 0).
     */
    static byte[] silence(double durationMs) {
        int samples = (int) Math.round(SAMPLE_RATE * (durationMs / 1000.0));
        return new byte[samples * 2];
    }

    // ======== NATŲ → DAŽNIO (Hz) KONVERSIJA ========

    /**
     * Konvertuoja natą (pvz., "C4", "G#5", "Bb3") į dažnį Hz pagal 12-TET sistemą.
     * Naudojame etaloną A4 = 440 Hz.
     */
    static double freq(String note) {
        note = note.trim().toUpperCase(Locale.ROOT);

        // Paimame pirmą simbolį (raidę natos)
        int i = 0;
        char l = note.charAt(i++);
        int semitone = switch (l) {
            case 'C' -> 0;
            case 'D' -> 2;
            case 'E' -> 4;
            case 'F' -> 5;
            case 'G' -> 7;
            case 'A' -> 9;
            case 'B' -> 11;
            default -> throw new IllegalArgumentException("Neteisinga nata: " + note);
        };

        // Patikriname, ar po to eina „#“ arba „B“ (bemolis)
        if (i < note.length() && (note.charAt(i) == '#' || note.charAt(i) == 'B')) {
            semitone += (note.charAt(i) == '#') ? 1 : -1;
            i++;
        }

        // Likutis – oktava (pvz., "4" iš "A4")
        int octave = Integer.parseInt(note.substring(i));

        // Apskaičiuojame MIDI numerį
        int midi = (octave + 1) * 12 + semitone;  // MIDI: C-1 = 0
        int a4 = (4 + 1) * 12 + 9;                // A4 = 69

        // Naudojame standartinę formulę: f = 440 * 2^((midi - 69)/12)
        return 440.0 * Math.pow(2, (midi - a4) / 12.0);
    }

    // ======== GARSO ATKŪRIMAS ========

    /**
     * Groja PCM buferį per sistemos garso įrenginį.
     */
    static void playPCM(byte[] pcm) throws LineUnavailableException {
        // Garso formatas: 16 bitų, 1 kanalas (mono), 44.1 kHz
        AudioFormat fmt = new AudioFormat(
                AudioFormat.Encoding.PCM_SIGNED,
                SAMPLE_RATE, 16, 1, 2, SAMPLE_RATE, false);

        // Sukuriame „SourceDataLine“, kuris leidžia srautą tiesiai į garsiakalbį
        try (SourceDataLine line = AudioSystem.getSourceDataLine(fmt)) {
            line.open(fmt);
            line.start();
            line.write(pcm, 0, pcm.length); // išsiunčiame visą buferį
            line.drain();                   // laukiam, kol baigs groti
        }
    }
}
