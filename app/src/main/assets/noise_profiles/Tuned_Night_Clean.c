/* Tuned RAW noise profile derived from bundled calibrated sensor curves. */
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

double compute_noise_model_entry_S(int plane, int sens) {
    static double noise_model_A[] = { 1.142673027185754e-06, 1.0645533958657123e-06, 1.0682909182386436e-06, 1.0867586575107437e-06 };
    static double noise_model_B[] = { -4.529006340240707e-06, -9.192163214830065e-07, -1.0627427919331903e-06, -2.922821504396708e-06 };
    double A = noise_model_A[plane];
    double B = noise_model_B[plane];
    double s = A * sens + B;
    return s < 0.0 ? 0.0 : s;
}

double compute_noise_model_entry_O(int plane, int sens) {
    static double noise_model_C[] = { 2.991108115992002e-12, 2.3209615561517506e-12, 2.4325982720890623e-12, 2.740225303339127e-12 };
    static double noise_model_D[] = { 1.453447790362473e-06, 1.395340030865583e-06, 1.4117742731771287e-06, 1.4020909911698713e-06 };
    double digital_gain = (sens / 800.0) < 1.0 ? 1.0 : (sens / 800.0);
    double C = noise_model_C[plane];
    double D = noise_model_D[plane];
    double o = C * sens * sens + D * digital_gain * digital_gain;
    return o < 0.0 ? 0.0 : o;
}
