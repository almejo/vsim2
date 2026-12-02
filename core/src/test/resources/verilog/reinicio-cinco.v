// An asynchronous reset to a value other than 0: the register loads 5 (0101) when rst rises.
module reinicio_cinco(
    input clk,
    input rst,
    input [3:0] d,
    output reg [3:0] q
);
    always @(posedge clk or posedge rst) begin
        if (rst) q <= 4'd5;
        else q <= d;
    end
endmodule
