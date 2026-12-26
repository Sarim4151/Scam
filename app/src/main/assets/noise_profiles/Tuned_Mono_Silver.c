/* Curated prebuilt RAW noise profile derived from bundled calibrated sensor curves. */
#include <stdio.h>
#include <assert.h>
double compute_noise_model_entry_S(int plane, int sens);
double compute_noise_model_entry_O(int plane, int sens);
int main(void) {
    for (int plane = 0; plane < 4; plane++) {
        for (int sens = 50; sens <= 3200; sens += 100) {
            double o = compute_noise_model_entry_O(plane, sens);
            double s = compute_noise_model_entry_S(plane, sens);
            printf("%d,%d,%lf,%lf\n", plane, sens, o, s);
        }
    }
    return 0;
}

double compute_noise_model_entry_S(int plane, int sens) {
    static double noise_model_A[] = { 1.2918498149709227e-06, 1.2872166870299502e-06, 1.2875116275548429e-06, 1.2937424595259225e-06 };
    static double noise_model_B[] = { 2.691487664000936e-06, 4.926306599472419e-06, 5.112006632217224e-06, 3.660818959739267e-06 };
    double A = noise_model_A[plane];
    double B = noise_model_B[plane];
    double s = A * sens + B;
    return s < 0.0 ? 0.0 : s;
}

double compute_noise_model_entry_O(int plane, int sens) {
    static double noise_model_C[] = { 1.7950279820487176e-11, 3.6517550798642715e-11, 3.784914429093321e-11, 1.8443418041175392e-11 };
    static double noise_model_D[] = { 1.9653745089212557e-07, 3.974947885840978e-07, 3.997480129367891e-07, 1.8906376504732452e-07 };
    double digital_gain = (sens / 800.0) < 1.0 ? 1.0 : (sens / 800.0);
    double C = noise_model_C[plane];
    double D = noise_model_D[plane];
    double o = C * sens * sens + D * digital_gain * digital_gain;
    return o < 0.0 ? 0.0 : o;
}
