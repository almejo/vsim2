// Multiplexor de 2 entradas de 1 bit: si sel vale 0 sale a, si vale 1 sale b.
module mux2 (
    input  a,
    input  b,
    input  sel,
    output y
);
    assign y = sel ? b : a;
endmodule
