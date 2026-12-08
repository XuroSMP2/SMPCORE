package de.smpcore.edit;

import java.util.Arrays;

/** Wachsende Liste von Block-Koordinaten (platzsparend, ohne Objekte pro Block). */
public final class Positions {
    public int[] x = new int[1024], y = new int[1024], z = new int[1024];
    public int size;

    public void add(int px, int py, int pz) {
        if (size == x.length) {
            int n = size * 2;
            x = Arrays.copyOf(x, n); y = Arrays.copyOf(y, n); z = Arrays.copyOf(z, n);
        }
        x[size] = px; y[size] = py; z[size] = pz; size++;
    }
}
