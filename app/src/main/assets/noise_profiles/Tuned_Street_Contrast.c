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
    static double noise_model_A[] = { 5.247831680408649e-07, 4.889060040272161e-07, 4.906224957836734e-07, 4.991039760419712e-07 };
    static double noise_model_B[] = { -2.0799880969994358e-06, -4.221586069033067e-07, -4.880744674063541e-07, -1.3423328390562657e-06 };
    double A = noise_model_A[plane];
    double B = noise_model_B[plane];
    double s = A * sens + B;
    return s < 0.0 ? 0.0 : s;
}

double compute_noise_model_entry_O(int plane, int sens) {
    static double noise_model_C[] = { 1.682498315245501e-12, 1.3055408753353595e-12, 1.3683365280500975e-12, 1.541376733128259e-12 };
    static double noise_model_D[] = { 8.17564382078891e-07, 7.848787673618904e-07, 7.941230286621348e-07, 7.886761825330525e-07 };
    double digital_gain = (sens / 800.0) < 1.0 ? 1.0 : (sens / 800.0);
    double C = noise_model_C[plane];
    double D = noise_model_D[plane];
    double o = C * sens * sens + D * digital_gain * digital_gain;
    return o < 0.0 ? 0.0 : o;
}
