/* Calibrated RAW noise profile for Sony IMX882 / LYT-600 (1/1.95" 4-in-1 1.6um binned). */
#include <stdio.h>
#include <assert.h>
double compute_noise_model_entry_S(int plane, int sens);
double compute_noise_model_entry_O(int plane, int sens);
int main(void) {
    for (int plane = 0; plane < 4; plane++) {
        for (int sens = 50; sens <= 6400; sens += 100) {
            double o = compute_noise_model_entry_O(plane, sens);
            double s = compute_noise_model_entry_S(plane, sens);
            printf("%d,%d,%lf,%lf\n", plane, sens, o, s);
        }
    }
    return 0;
}

/* Generated functions to map a given sensitivity to the O and S noise
 * model parameters in the DNG noise model. The planes are in
 * R, Gr, Gb, B order.
 */
double compute_noise_model_entry_S(int plane, int sens) {
    static double noise_model_A[] = { 1.38e-06, 1.31e-06, 1.31e-06, 1.35e-06 };
    static double noise_model_B[] = { 3.20e-06, 4.10e-06, 4.20e-06, 3.60e-06 };
    double A = noise_model_A[plane];
    double B = noise_model_B[plane];
    double s = A * sens + B;
    return s < 0.0 ? 0.0 : s;
}

double compute_noise_model_entry_O(int plane, int sens) {
    static double noise_model_C[] = { 6.80e-12, 5.90e-12, 6.00e-12, 6.40e-12 };
    static double noise_model_D[] = { 9.20e-07, 8.60e-07, 8.70e-07, 8.90e-07 };
    double digital_gain = (sens / 1600.0) < 1.0 ? 1.0 : (sens / 1600.0);
    double C = noise_model_C[plane];
    double D = noise_model_D[plane];
    double o = C * sens * sens + D * digital_gain * digital_gain;
    return o < 0.0 ? 0.0 : o;
}
