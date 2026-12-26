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
    static double noise_model_A[] = { 1.396600366560366e-06, 1.3011208171692039e-06, 1.3056889000694531e-06, 1.32826058140202e-06 };
    static double noise_model_B[] = { -5.53545219362753e-06, -1.1234866151458967e-06, -1.2989078568072324e-06, -3.5723373942626425e-06 };
    double A = noise_model_A[plane];
    double B = noise_model_B[plane];
    double s = A * sens + B;
    return s < 0.0 ? 0.0 : s;
}

double compute_noise_model_entry_O(int plane, int sens) {
    static double noise_model_C[] = { 3.925829402239503e-12, 3.0462620424491726e-12, 3.1927852321168942e-12, 3.5965457106326042e-12 };
    static double noise_model_D[] = { 1.9076502248507457e-06, 1.8313837905110777e-06, 1.8529537335449813e-06, 1.8402444259104559e-06 };
    double digital_gain = (sens / 666.0) < 1.0 ? 1.0 : (sens / 666.0);
    double C = noise_model_C[plane];
    double D = noise_model_D[plane];
    double o = C * sens * sens + D * digital_gain * digital_gain;
    return o < 0.0 ? 0.0 : o;
}
