// Undefined (x) bits in two places: each note must say where. u is all x; t mixes inputs and constants.
module indefinidos(
    input [3:0] b,
    input [3:0] c,
    output [3:0] u,
    output [3:0] t
);
    assign u = b + 4'bx01x;
    assign t = {c[1:0], 2'bx1};
endmodule
