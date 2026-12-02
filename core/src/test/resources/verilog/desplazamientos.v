// Right shifts of an operand wider than the result: Yosys shifts the whole operand and then cuts.
module desplazamientos(
    input [7:0] w,
    input signed [7:0] sw,
    input [1:0] s,
    output [3:0] estrecho,
    output [3:0] aritmetico,
    output [7:0] ancho
);
    assign estrecho = w >> s;
    assign aritmetico = sw >>> s;
    assign ancho = w >> s;
endmodule
