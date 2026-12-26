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
    static double noise_model_A[] = { 1.429458363030155e-07, 1.4282456573294726e-07, 1.4241104826820497e-07, 1.416317054255174e-07 };
    static double noise_model_B[] = { -1.6067137451679577e-07, -3.9308924781339394e-07, -4.152823988540517e-07, -3.0607873615372676e-07 };
    double A = noise_model_A[plane];
    double B = noise_model_B[plane];
    double s = A * sens + B;
    return s < 0.0 ? 0.0 : s;
}

double compute_noise_model_entry_O(int plane, int sens) {
    static double noise_model_C[] = { 1.0827527664749307e-13, 1.077977928975656e-13, 1.0823548822923802e-13, 1.0566510585613836e-13 };
    static double noise_model_D[] = { 1.706853243071549e-07, 1.660772616088586e-07, 1.6710548083675532e-07, 1.665954517374705e-07 };
    double digital_gain = (sens / 9100.0) < 1.0 ? 1.0 : (sens / 9100.0);
    double C = noise_model_C[plane];
    double D = noise_model_D[plane];
    double o = C * sens * sens + D * digital_gain * digital_gain;
    return o < 0.0 ? 0.0 : o;
}
