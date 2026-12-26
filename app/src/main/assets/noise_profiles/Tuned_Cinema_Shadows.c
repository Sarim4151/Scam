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
    static double noise_model_A[] = { 3.7286221014903575e-07, 3.529055198006402e-07, 3.5645033311254615e-07, 3.685034766364958e-07 };
    static double noise_model_B[] = { -6.576396766289188e-06, -1.5415322821105494e-06, -2.4610785822186396e-06, -4.806910668638132e-06 };
    double A = noise_model_A[plane];
    double B = noise_model_B[plane];
    double s = A * sens + B;
    return s < 0.0 ? 0.0 : s;
}

double compute_noise_model_entry_O(int plane, int sens) {
    static double noise_model_C[] = { 6.697968055718304e-13, 6.203077082154715e-13, 6.039322499359607e-13, 6.722654316901448e-13 };
    static double noise_model_D[] = { 5.043572298673182e-07, 4.7417077671846846e-07, 4.5260532158005435e-07, 4.611328797508565e-07 };
    double digital_gain = (sens / 6400.0) < 1.0 ? 1.0 : (sens / 6400.0);
    double C = noise_model_C[plane];
    double D = noise_model_D[plane];
    double o = C * sens * sens + D * digital_gain * digital_gain;
    return o < 0.0 ? 0.0 : o;
}
