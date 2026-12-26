/* Curated prebuilt RAW noise profile derived from bundled calibrated sensor curves. */
#include <stdio.h>
#include <assert.h>
double compute_noise_model_entry_S(int plane, int sens);
double compute_noise_model_entry_O(int plane, int sens);
int main(void) {
    for (int plane = 0; plane < 4; plane++) {
        for (int sens = 50; sens <= 12700; sens += 100) {
            double o = compute_noise_model_entry_O(plane, sens);
            double s = compute_noise_model_entry_S(plane, sens);
            printf("%d,%d,%lf,%lf\n", plane, sens, o, s);
        }
    }
    return 0;
}

double compute_noise_model_entry_S(int plane, int sens) {
    static double noise_model_A[] = { 3.999794617962383e-07, 3.785713757861413e-07, 3.823739937025495e-07, 3.953037294827864e-07 };
    static double noise_model_B[] = { -7.054680167473855e-06, -1.6536437208094983e-06, -2.640066115470904e-06, -5.156504171811814e-06 };
    double A = noise_model_A[plane];
    double B = noise_model_B[plane];
    double s = A * sens + B;
    return s < 0.0 ? 0.0 : s;
}

double compute_noise_model_entry_O(int plane, int sens) {
    static double noise_model_C[] = { 6.449895164765775e-13, 5.973333486519355e-13, 5.815643888272214e-13, 6.473667119979172e-13 };
    static double noise_model_D[] = { 4.856773324648249e-07, 4.5660889609926594e-07, 4.358421615215338e-07, 4.4405388420452846e-07 };
    double digital_gain = (sens / 6400.0) < 1.0 ? 1.0 : (sens / 6400.0);
    double C = noise_model_C[plane];
    double D = noise_model_D[plane];
    double o = C * sens * sens + D * digital_gain * digital_gain;
    return o < 0.0 ? 0.0 : o;
}
