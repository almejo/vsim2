// A register with an initial value: Verilog says 13 before the first edge, VSim's registers start at 0.
module inicial(
    input clk,
    input [3:0] d,
    output [3:0] q
);
    reg [3:0] valor = 4'd13;
    always @(posedge clk) valor <= d;
    assign q = valor;
endmodule
