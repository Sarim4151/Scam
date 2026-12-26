/* Curated prebuilt RAW noise profile derived from bundled calibrated sensor curves. */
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
    static double noise_model_A[] = { 1.608206482705876e-06, 1.4982603349221135e-06, 1.5035205515951279e-06, 1.5295121846447503e-06 };
    static double noise_model_B[] = { -6.3741570714498835e-06, -1.293711859864972e-06, -1.495712077535601e-06, -4.113600635817588e-06 };
    double A = noise_model_A[plane];
    double B = noise_model_B[plane];
    double s = A * sens + B;
    return s < 0.0 ? 0.0 : s;
}

double compute_noise_model_entry_O(int plane, int sens) {
    static double noise_model_C[] = { 4.673606431237503e-12, 3.62650243148711e-12, 3.800934800139159e-12, 4.281602036467386e-12 };
    static double noise_model_D[] = { 2.271012172441364e-06, 2.1802187982274733e-06, 2.2058973018392633e-06, 2.1907671737029235e-06 };
    double digital_gain = (sens / 666.0) < 1.0 ? 1.0 : (sens / 666.0);
    double C = noise_model_C[plane];
    double D = noise_model_D[plane];
    double o = C * sens * sens + D * digital_gain * digital_gain;
    return o < 0.0 ? 0.0 : o;
}
