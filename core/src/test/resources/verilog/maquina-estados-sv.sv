// A small machine whose states are declared as wires and whose register is set in an initial block: slang refuses
// to read a net during design initialization, Yosys's classic reader accepts it.
module contador_pasos(input clk, input rst, input avanzar, output [1:0] fase);
    reg [1:0] posicion;
    always @(posedge clk)
        if (rst) posicion <= 2'd0;
        else if (avanzar) posicion <= posicion + 2'd1;
    assign fase = posicion;
endmodule

module maquina_estados_sv(input clk, input reset, input go, output busy, output [1:0] pasos);
    wire [1:0] idle = 0, running = 1, finishing = 2;
    reg [1:0] state;
    initial state = idle;
    always @(posedge clk)
        case (state)
            idle: if (go) state <= running;
            running: state <= finishing;
            default: state <= idle;
        endcase
    assign busy = state != idle;
    contador_pasos contador(.clk(clk), .rst(reset), .avanzar(state == running), .fase(pasos));
endmodule
