// Rebanadas, concatenaciones y constantes dentro de un bus.
module buses (
    input  [3:0] a,
    input  [3:0] b,
    output [3:0] y,
    output       bit2,
    output [4:0] z
);
    assign y    = {a[1:0], b[3], 1'b1};
    assign bit2 = a[2] & b[0];
    assign z    = {1'b0, a[3:2], b[1:0]} ^ 5'b10101;
endmodule
