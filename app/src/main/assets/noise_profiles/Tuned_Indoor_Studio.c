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
    static double noise_model_A[] = { 9.141384217486033e-07, 8.516427166925699e-07, 8.54632734590915e-07, 8.69406926008595e-07 };
    static double noise_model_B[] = { -3.6232050721925654e-06, -7.353730571864052e-07, -8.501942335465522e-07, -2.3382572035173664e-06 };
    double A = noise_model_A[plane];
    double B = noise_model_B[plane];
    double s = A * sens + B;
    return s < 0.0 ? 0.0 : s;
}

double compute_noise_model_entry_O(int plane, int sens) {
    static double noise_model_C[] = { 2.7106917301177513e-12, 2.103371410262524e-12, 2.2045421840807123e-12, 2.483329181151084e-12 };
    static double noise_model_D[] = { 1.317187060015991e-06, 1.2645269029719344e-06, 1.2794204350667728e-06, 1.2706449607476957e-06 };
    double digital_gain = (sens / 800.0) < 1.0 ? 1.0 : (sens / 800.0);
    double C = noise_model_C[plane];
    double D = noise_model_D[plane];
    double o = C * sens * sens + D * digital_gain * digital_gain;
    return o < 0.0 ? 0.0 : o;
}
