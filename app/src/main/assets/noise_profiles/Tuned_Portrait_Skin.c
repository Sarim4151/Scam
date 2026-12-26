/* Curated prebuilt RAW noise profile derived from bundled calibrated sensor curves. */
#include <stdio.h>
#include <assert.h>
double compute_noise_model_entry_S(int plane, int sens);
double compute_noise_model_entry_O(int plane, int sens);
int main(void) {
    for (int plane = 0; plane < 4; plane++) {
        for (int sens = 50; sens <= 9100; sens += 100) {
            double o = compute_noise_model_entry_O(plane, sens);
            double s = compute_noise_model_entry_S(plane, sens);
            printf("%d,%d,%lf,%lf\n", plane, sens, o, s);
        }
    }
    return 0;
}

double compute_noise_model_entry_S(int plane, int sens) {
    static double noise_model_A[] = { 2.881207987515276e-07, 2.726997198459492e-07, 2.754388937687857e-07, 2.847526864918377e-07 };
    static double noise_model_B[] = { -5.081761137587099e-06, -1.1911840361763337e-06, -1.9017425408053122e-06, -3.714430971220374e-06 };
    double A = noise_model_A[plane];
    double B = noise_model_B[plane];
    double s = A * sens + B;
    return s < 0.0 ? 0.0 : s;
}

double compute_noise_model_entry_O(int plane, int sens) {
    static double noise_model_C[] = { 6.201822273813244e-13, 5.743589890883994e-13, 5.591965277184821e-13, 6.224679923056897e-13 };
    static double noise_model_D[] = { 4.669974350623316e-07, 4.3904701548006336e-07, 4.1907900146301324e-07, 4.2697488865820047e-07 };
    double digital_gain = (sens / 6400.0) < 1.0 ? 1.0 : (sens / 6400.0);
    double C = noise_model_C[plane];
    double D = noise_model_D[plane];
    double o = C * sens * sens + D * digital_gain * digital_gain;
    return o < 0.0 ? 0.0 : o;
}
