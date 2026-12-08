// An inferred latch: the classic mistake of an incomplete if.
module cerrojo(
    input en,
    input [1:0] d,
    output reg [1:0] q
);
    always @* begin
        if (en) q = d;
    end
endmodule
