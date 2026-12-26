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
    static double noise_model_A[] = { 5.864444566277559e-08, 5.8594693634029646e-08, 5.842504544336614e-08, 5.810531504636611e-08 };
    static double noise_model_B[] = { -6.59164613402239e-08, -1.6126738371831546e-07, -1.70372266196534e-07, -1.255707635502469e-07 };
    double A = noise_model_A[plane];
    double B = noise_model_B[plane];
    double s = A * sens + B;
    return s < 0.0 ? 0.0 : s;
}

double compute_noise_model_entry_O(int plane, int sens) {
    static double noise_model_C[] = { 4.3310110658997234e-14, 4.311911715902625e-14, 4.3294195291695216e-14, 4.226604234245535e-14 };
    static double noise_model_D[] = { 6.827412972286198e-08, 6.643090464354345e-08, 6.684219233470214e-08, 6.663818069498821e-08 };
    double digital_gain = (sens / 9100.0) < 1.0 ? 1.0 : (sens / 9100.0);
    double C = noise_model_C[plane];
    double D = noise_model_D[plane];
    double o = C * sens * sens + D * digital_gain * digital_gain;
    return o < 0.0 ? 0.0 : o;
}
