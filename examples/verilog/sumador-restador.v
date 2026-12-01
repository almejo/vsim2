// Sumador/restador de 4 bits: si resta vale 0 calcula a + b, si vale 1 calcula a - b.
module sumador_restador (
    input  [3:0] a,
    input  [3:0] b,
    input        resta,
    output [3:0] y
);
    assign y = resta ? a - b : a + b;
endmodule
