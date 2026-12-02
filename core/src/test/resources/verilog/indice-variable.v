// A bit chosen by a variable index (a[s]) and a slice (a[s +: 2]).
module indice_variable(
    input [7:0] a,
    input [2:0] s,
    output bit1,
    output [1:0] trozo
);
    assign bit1 = a[s];
    assign trozo = a[s +: 2];
endmodule
