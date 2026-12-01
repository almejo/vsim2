// Reset asincrono activo en bajo y una entrada de dos bits: a[1] y a[0] son dos entradas de la maquina.
module maquina_reset_bajo (
    input        clk,
    input        rst_n,
    input  [1:0] a,
    output       z
);
    localparam UNO  = 2'd0;
    localparam DOS  = 2'd1;
    localparam TRES = 2'd3;

    reg [1:0] state;

    always @(posedge clk or negedge rst_n) begin
        if (!rst_n)
            state <= UNO;
        else case (state)
            UNO:  state <= a[1] ? DOS : UNO;
            DOS:  state <= a[0] & a[1] ? TRES : DOS;
            TRES: state <= UNO;
            default: state <= UNO;
        endcase
    end

    assign z = (state == TRES) & a[0];
endmodule
